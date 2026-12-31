package dev.cordless.loft.ui.screens.systems

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.decode.DataSource
import coil3.request.ImageRequest
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.scrape.CachedMedia
import dev.cordless.loft.data.scrape.MediaCache
import dev.cordless.loft.data.scrape.MediaKey
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.loft
import dev.cordless.loft.ui.theme.Motion

/** What a tile shows, in order. Platforms look best with their square icon, games with their box. */
internal val PlatformArt = listOf(MediaKind.Icon, MediaKind.Cover)
internal val GameArt = listOf(MediaKind.Cover, MediaKind.Icon, MediaKind.TitleScreen)

/** Width divided by height, or null when it was never measured. */
internal val CachedMedia.aspect: Float? get() = if (width > 0 && height > 0) width.toFloat() / height else null

/** The art index, followed once for a whole screen, so a tile that scrolls in only has to look something up. */
internal class ArtIndex(val cache: MediaCache, private val state: State<Map<MediaKey, CachedMedia>>) {
    val all get() = state.value
}

private val LocalArtIndex = compositionLocalOf<ArtIndex?> { null }

@Composable
internal fun ProvideArt(content: @Composable () -> Unit) = CompositionLocalProvider(LocalArtIndex provides collectArt(), content = content)

@Composable
private fun collectArt(): ArtIndex? {
    val context = LocalContext.current
    val volume by context.loft.library.artwork.volume.collectAsState()
    val cache = volume?.cache ?: return null
    return key(cache) {
        val state = cache.state.collectAsState()
        remember { ArtIndex(cache, state) }
    }
}

@Composable
private fun artIndex(): ArtIndex? = LocalArtIndex.current ?: collectArt()

@Composable
internal fun rememberMediaCache(): MediaCache? = artIndex()?.cache

/** Something read from the art index. Whoever asks is only drawn again when the answer changes. */
@Composable
internal fun <T> rememberFromArt(vararg about: Any?, nothing: T, read: (Map<MediaKey, CachedMedia>) -> T): T {
    val index = artIndex() ?: return nothing
    // As one list: spread out, the compiler does not see them change.
    return key(index, about.asList()) { remember { derivedStateOf { read(index.all) } }.value }
}

/** The art there is for [id], best first. */
@Composable
internal fun rememberArt(id: String, kinds: List<MediaKind>): List<CachedMedia> =
    rememberFromArt(id, kinds, nothing = emptyList()) { all -> kinds.mapNotNull { all[MediaKey(id, it)] } }

/**
 * Art that fills its tile from edge to edge. While it is read only [waiting] shows, never the drawn
 * [face], so a tile does not change its mind in front of the player.
 */
@Composable
internal fun ArtPicture(art: List<CachedMedia>, waiting: Color, modifier: Modifier = Modifier, face: @Composable () -> Unit) {
    val cache = rememberMediaCache()
    var broken by remember(art) { mutableIntStateOf(0) }
    val media = art.getOrNull(broken)
    Box(modifier) {
        if (cache == null || media == null) face() else key(media.path, media.addedAt) {
            val context = LocalContext.current
            val request = remember {
                val file = cache.fileOf(media)
                ImageRequest.Builder(context).data(file).memoryCacheKey("${file.path}:${media.addedAt}").build()
            }
            val shown = remember { Animatable(0f) }
            var source by remember { mutableStateOf<DataSource?>(null) }
            LaunchedEffect(source) { if (source != null) shown.animateTo(1f, Motion.fast()) }
            LaunchedEffect(Unit) { cache.markUsed(media.gameId, media.kind) }
            Box(Modifier.fillMaxSize().background(waiting))
            AsyncImage(
                request, contentDescription = null, contentScale = ContentScale.Crop,
                // What is still in memory is simply there; only something new makes an entrance.
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (source == DataSource.MEMORY_CACHE) 1f else shown.value },
                onSuccess = { source = it.result.dataSource },
                onError = { broken++ },
            )
        }
    }
}

/** The shape to lay a shelf of [games] out for, see [shelfAspect]. */
@Composable
internal fun rememberShelfAspect(box: Float, games: List<Game>): Float = rememberFromArt(box, games, nothing = box) { all ->
    val art = games.mapNotNull { game -> GameArt.firstNotNullOfOrNull { all[MediaKey(game.id, it)] }?.aspect }
    shelfAspect(box, art, games.size)
}
