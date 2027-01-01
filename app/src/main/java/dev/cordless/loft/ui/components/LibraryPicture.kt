package dev.cordless.loft.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.data.scrape.CachedMedia
import dev.cordless.loft.data.scrape.MediaCache
import dev.cordless.loft.data.scrape.MediaKey
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.loft
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Coil receives a private, sized local image only. A cache miss never issues a network request. A game that is an
 * app wears the app's icon until it has art of its own.
 */
@Composable
internal fun LibraryPicture(
    id: String,
    kinds: List<MediaKind>,
    modifier: Modifier = Modifier,
    scale: ContentScale = ContentScale.Fit,
    fallback: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val ref = if (MediaKind.Icon in kinds || MediaKind.Cover in kinds) context.loft.library.appOf(id) else null
    val plain: @Composable () -> Unit = if (ref == null) fallback else ({ AppPicture(ref, fallback) })
    val volume by context.loft.library.artwork.volume.collectAsState()
    val cache = volume?.cache
    Box(modifier, contentAlignment = Alignment.Center) {
        // Restart state, not just the collector, so the previous game can never flash over the next one.
        key(cache, id, kinds) {
            val images = if (cache == null) emptyList() else {
                val keys = remember { kinds.map { MediaKey(id, it) } }
                val choices = remember {
                    cache.state.map { all -> keys.mapNotNull { all[it] } }.distinctUntilChanged()
                }
                val initial = remember { keys.mapNotNull { cache.state.value[it] } }
                choices.collectAsState(initial = initial).value
            }
            PictureContent(cache, images, face = plain) { image, request, failed ->
                AsyncImage(
                    request, contentDescription = null, modifier = Modifier.fillMaxSize(),
                    contentScale = if (scale == ContentScale.Crop) image.framing.fill else scale,
                    alignment = if (scale == ContentScale.Crop) image.framing.alignment else Alignment.Center,
                    onError = { failed() },
                )
            }
        }
    }
}

internal sealed interface PictureChoice {
    data object Waiting : PictureChoice
    data object Face : PictureChoice
    data class Image(val media: CachedMedia) : PictureChoice
}

/** Null means the volume is still mounting. An indexed file owns its slot from the first frame. */
internal fun pictureChoice(images: List<CachedMedia>?, failed: Int, unavailable: Boolean = false): PictureChoice {
    if (images == null && !unavailable) return PictureChoice.Waiting
    val media = images?.getOrNull(failed) ?: return PictureChoice.Face
    return PictureChoice.Image(media)
}

@Composable
internal fun PictureContent(
    cache: MediaCache?, images: List<CachedMedia>, waiting: @Composable () -> Unit = {},
    face: @Composable () -> Unit,
    content: @Composable (CachedMedia, ImageRequest, () -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val offline = cache == null && context.loft.library.artwork.unavailable.collectAsState().value
    val versions = remember(images) { images.map { it.path to it.addedAt } }
    var position by remember(cache, versions) { mutableIntStateOf(0) }
    val attempt = position
    when (val choice = pictureChoice(if (cache == null) null else images, attempt, offline)) {
        PictureChoice.Waiting -> waiting()
        PictureChoice.Face -> face()
        is PictureChoice.Image -> {
            val store = checkNotNull(cache)
            val media = choice.media
            key(store, media.path, media.addedAt) {
                val request = remember(context) {
                    val file = store.fileOf(media)
                    ImageRequest.Builder(context).data(file).memoryCacheKey("${file.path}:${media.addedAt}").build()
                }
                LaunchedEffect(Unit) { store.markUsed(media.gameId, media.kind) }
                waiting()
                content(media, request) { position = attempt + 1 }
            }
        }
    }
}

/** Icons are square and boxes often are not, so the rest of the box takes the icon's colour. */
@Composable
internal fun AppPicture(ref: AppRef, fallback: @Composable () -> Unit) {
    val apps = LocalContext.current.loft.installedApps
    var px by remember { mutableIntStateOf(0) }
    var isNearlySquare by remember { mutableStateOf(true) }
    val onSize = Modifier.fillMaxSize().onSizeChanged { isNearlySquare = maxOf(it.width, it.height) <= minOf(it.width, it.height) * 1.35f; px = iconSizeFor(minOf(it.width, it.height)) }
    Box(onSize, contentAlignment = Alignment.Center) {
        if (px > 0) androidx.compose.runtime.key(ref, px) {
            val icon by produceState(apps.cachedIcon(ref, px), apps.changes) { value = apps.icon(ref, px) ?: value }
            val image = icon
            if (image == null) {
                fallback()
            } else {
                val behind = apps.tintOf(ref) ?: Color.Transparent
                Image(image, contentDescription = null, Modifier.fillMaxSize().background(behind), contentScale = if (isNearlySquare) ContentScale.Crop else ContentScale.Fit)
            }
        }
    }
}

/** A few fixed sizes, so a cover that grows does not have its icon drawn again at every step. */
internal fun iconSizeFor(side: Int): Int = if (side <= 0) 0 else iconSizes.firstOrNull { it >= side } ?: iconSizes.last()

private val iconSizes = listOf(96, 192, 320)
