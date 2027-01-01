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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.decode.DataSource
import coil3.request.ImageRequest
import coil3.size.Precision
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.scrape.CachedMedia
import dev.cordless.loft.data.scrape.MediaCache
import dev.cordless.loft.data.scrape.MediaKey
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.loft
import dev.cordless.loft.ui.components.alignment
import dev.cordless.loft.ui.components.fill
import dev.cordless.loft.ui.theme.Loft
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
internal fun ArtPicture(
    art: List<CachedMedia>, waiting: Color, modifier: Modifier = Modifier,
    /** The shape of the card. Art of another shape is shown whole on it, never cut, and its own colours fill the rest. */
    card: Float? = null,
    face: @Composable () -> Unit,
) {
    val cache = rememberMediaCache()
    var broken by remember(art.map { it.path to it.addedAt }) { mutableIntStateOf(0) }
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
            val isWhole = card != null && media.framing.isPlain && media.aspect?.let { !fills(it, card) } == true
            val fade = Modifier.fillMaxSize().graphicsLayer { alpha = if (source == DataSource.MEMORY_CACHE) 1f else shown.value }
            if (isWhole) {
                // Read at a handful of pixels and stretched over the card: as soft as a blur, and it costs nothing.
                val soft = remember { request.newBuilder().memoryCacheKey("${media.path}:${media.addedAt}:soft").size(SOFT_SIDE).precision(Precision.EXACT).build() }
                val shade = Loft.colors.scrim
                AsyncImage(
                    soft, contentDescription = null, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High,
                    modifier = fade.drawWithContent {
                        drawContent()
                        drawRect(shade, alpha = SOFT_SHADE)
                    },
                )
            }
            AsyncImage(
                request, contentDescription = null, contentScale = if (isWhole) ContentScale.Fit else media.framing.fill,
                alignment = media.framing.alignment,
                // What is still in memory is simply there; only something new makes an entrance.
                modifier = fade,
                onSuccess = { source = it.result.dataSource },
                onError = { broken++ },
            )
        }
    }
}

/** The pixels a backing is made of, and how far it steps back behind the cover. */
private const val SOFT_SIDE = 12
private const val SOFT_SHADE = 0.25f

/** The shape of the cards on shelf [systemId]: the one the player picked, or else that of the box and its art. */
@Composable
internal fun rememberCoverAspect(state: LibraryState, systemId: String): Float {
    val box = state.entry(systemId)?.system?.coverAspect ?: 1f
    val shape = state.prefs.of(systemId).look.shape
    return if (shape != CoverShape.Box) shape.aspectFor(box) else rememberShelfAspect(box, state.games(systemId))
}

/** The shape to lay a shelf of [games] out for, see [shelfAspect]. */
@Composable
internal fun rememberShelfAspect(box: Float, games: List<Game>): Float = rememberFromArt(box, games, nothing = box) { all ->
    val art = games.mapNotNull { game -> GameArt.firstNotNullOfOrNull { all[MediaKey(game.id, it)] }?.aspect }
    shelfAspect(box, art, games.size)
}
