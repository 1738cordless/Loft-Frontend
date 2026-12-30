package dev.cordless.loft.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.cordless.loft.data.scrape.MediaKey
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.loft
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Coil receives a private, sized local image only. A cache miss never issues a network request. */
@Composable
internal fun LibraryPicture(
    id: String,
    kinds: List<MediaKind>,
    modifier: Modifier = Modifier,
    scale: ContentScale = ContentScale.Fit,
    fallback: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val volume by context.loft.library.artwork.volume.collectAsState()
    val cache = volume?.cache
    Box(modifier, contentAlignment = Alignment.Center) {
        if (cache == null) {
            fallback()
            return@Box
        }
        val keys = remember(id, kinds) { kinds.map { MediaKey(id, it) } }
        val choices = remember(cache, keys) { cache.state.map { all -> keys.mapNotNull { all[it] } }.distinctUntilChanged() }
        // Restart state, not just the collector, so the previous game can never flash over the next one.
        androidx.compose.runtime.key(cache, keys) {
            val images by choices.collectAsState(initial = keys.mapNotNull { cache.state.value[it] })
            var position by remember(images) { mutableIntStateOf(0) }
            val image = images.getOrNull(position)
            if (image == null) {
                fallback()
            } else androidx.compose.runtime.key(image) {
                val request = remember(context, image) {
                    val file = cache.fileOf(image)
                    ImageRequest.Builder(context).data(file).memoryCacheKey("${file.path}:${image.addedAt}").build()
                }
                var ready by remember { mutableStateOf(false) }
                if (!ready) fallback()
                AsyncImage(
                    request, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = scale,
                    onSuccess = { ready = true },
                    onError = { position++ },
                )
                LaunchedEffect(image) { cache.markUsed(id, image.kind) }
            }
        }
    }
}
