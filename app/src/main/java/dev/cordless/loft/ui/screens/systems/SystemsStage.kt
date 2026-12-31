package dev.cordless.loft.ui.screens.systems

import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import coil3.compose.asPainter
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.data.scrape.CachedMedia
import dev.cordless.loft.data.scrape.MediaCache
import dev.cordless.loft.data.scrape.MediaKey
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.data.scrape.platformArtId
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.ScreenEdge
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import kotlin.math.abs
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/** What the stage is about: a platform, or one of its games. */
internal data class Subject(val systemId: String, val gameId: String?) {
    val artId: String get() = gameId ?: platformArtId(systemId)
}

/**
 * The top screen: a background from edge to edge and the marquee in the middle, nothing else. Without a
 * marquee the name is set large in its place; without a background the platform's own paper fills in.
 */
@Composable
internal fun SystemsStage(state: LibraryState, onPress: (PadAction) -> Unit, modifier: Modifier) {
    if (state.loading != Loading.Ready) return Box(modifier)
    val now = subjectOf(state) ?: return EmptyStage(modifier)
    val subject = rested(now)
    BoxWithConstraints(modifier) {
        val size = with(LocalDensity.current) { IntSize(maxWidth.roundToPx(), maxHeight.roundToPx()) }
        val art = rememberStageArt(subject, state.lookOf(subject), size) { neighboursOf(state) }
        if (art != null) {
            Ground(art, state)
            Scrim(art)
            Marquee(art, state, DpSize(maxWidth, maxHeight))
        }
    }
    if (LocalSingleScreen.current) Box(modifier) { NameBar(state, ScreenEdge.TopStart, onPress, Modifier.align(Alignment.TopStart)) }
}

private fun LibraryState.lookOf(subject: Subject): ShelfLook =
    if (subject.gameId == null) prefs.shelf else prefs.of(subject.systemId).look

private fun subjectOf(state: LibraryState): Subject? {
    val systemId = state.system?.system?.id ?: return null
    // A game stands on the paper of its own platform, whichever shelf it was found on.
    val game = if (state.level == Level.Systems) null else state.game(systemId)
    return Subject(game?.systemId ?: systemId, game?.id)
}

/** The ones a single press to the side would show. */
private fun neighboursOf(state: LibraryState): List<Subject> {
    if (state.level == Level.Systems) {
        return listOf(1, -1).mapNotNull { state.systems.getOrNull(state.systemIndex + it) }.map { Subject(it.system.id, null) }
    }
    val systemId = state.system?.system?.id ?: return emptyList()
    val games = state.games(systemId)
    val at = state.gameIndex(systemId)
    return listOf(1, -1).mapNotNull { games.getOrNull(at + it) }.map { Subject(it.systemId, it.id) }
}

/** The pictures of one subject. They are swapped together, and only once both have been read. */
private class StageArt(val subject: Subject, val hero: LoadedArt?, val logo: LoadedArt?) {
    /** Equal for two subjects that look the same from behind, so nothing fades between them. */
    val ground: Any get() = hero?.let { it.media.path to it.media.addedAt } ?: subject.systemId
}

private data class StageWish(val subject: Subject, val hero: CachedMedia?, val logo: CachedMedia?)

private fun wish(subject: Subject, look: ShelfLook, all: Map<MediaKey, CachedMedia>) = StageWish(
    subject,
    if (look.background) {
        all[MediaKey(subject.artId, MediaKind.Hero)] ?: all[MediaKey(subject.artId, MediaKind.Screenshot)]
            // A game without a background stands in front of the one of its platform.
            ?: all[MediaKey(platformArtId(subject.systemId), MediaKind.Hero)]
    } else {
        null
    },
    if (look.marquee) all[MediaKey(subject.artId, MediaKind.Logo)] else null,
)

@Composable
private fun rememberStageArt(subject: Subject, look: ShelfLook, size: IntSize, neighbours: () -> List<Subject>): StageArt? {
    val context = LocalContext.current
    val cache = rememberMediaCache()
    val wish = rememberFromArt(subject, look.background, look.marquee, nothing = StageWish(subject, null, null)) { wish(subject, look, it) }
    var art by remember { mutableStateOf<StageArt?>(null) }
    LaunchedEffect(wish, size, cache) {
        art = if (cache == null) StageArt(subject, null, null) else readBoth(context, cache, wish, size)
        if (cache == null) return@LaunchedEffect
        wish.hero?.let { cache.markUsed(it.gameId, it.kind) }
        wish.logo?.let { cache.markUsed(it.gameId, it.kind) }
        // Only when the player rests here, so a held direction never reads art it flies past.
        delay(Motion.SLOW.toLong())
        neighbours().forEach { next -> wish(next, look, cache.state.value).hero?.let { warmArt(context, cache, it, size) } }
    }
    return art
}

private suspend fun readBoth(context: Context, cache: MediaCache, wish: StageWish, size: IntSize): StageArt {
    val logoSize = IntSize((size.width * MARQUEE_WIDTH).toInt(), (size.height * MARQUEE_HEIGHT).toInt())
    return coroutineScope {
        val hero = async { wish.hero?.let { readArt(context, cache, it, size, fill = true) } }
        val logo = async { wish.logo?.let { readArt(context, cache, it, logoSize, fill = false) } }
        StageArt(wish.subject, hero.await(), logo.await())
    }
}

/** The new background comes in over the old one, so the light never dips between two pictures. */
@Composable
private fun Ground(art: StageArt, state: LibraryState) {
    val layer = remember { floatArrayOf(0f) }
    AnimatedContent(
        art, Modifier.fillMaxSize(), contentKey = { it.ground }, label = "background",
        transitionSpec = {
            layer[0]++
            ContentTransform(fadeIn(tween(Motion.SLOW, easing = Motion.Standard)), fadeOut(snap(Motion.SLOW)), layer[0], null)
        },
    ) { shown ->
        if (shown.hero != null) {
            val context = LocalContext.current
            Image(
                remember(shown.hero) { shown.hero.image.asPainter(context) }, contentDescription = null,
                Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
            )
        } else {
            Wash(shown, state)
        }
    }
}

/** The platform's paper over the whole screen, with its mark printed on it larger than the screen. */
@Composable
private fun Wash(art: StageArt, state: LibraryState) {
    val system = state.entry(art.subject.systemId)?.system ?: return
    val dress = state.dressOf(system)
    val dark = art.isDark(!Loft.colors.isLight)
    val print = painterResource(dress.mark.icon)
    Box(
        Modifier.fillMaxSize().drawBehind {
            drawRect(facePaper(dress.hue, dark))
            markPattern(print, patternInk(dress.hue, dark), seedOf(system.id))
        },
    )
}

/** Paper follows the theme, except under a marquee that could not be seen on it. */
private fun StageArt.isDark(themeIsDark: Boolean): Boolean {
    val brightness = logo?.media?.brightness ?: return themeIsDark
    return if (themeIsDark) brightness > DARK_LOGO else brightness > PALE_LOGO
}

/** One even shade over the background, only as strong as the marquee or the name in front of it needs. */
@Composable
private fun Scrim(art: StageArt) {
    val colors = Loft.colors
    val need = if (art.hero == null) 0f else scrimFor(art.hero.media.brightness, art.logo != null, art.logo?.media?.brightness)
    val shown = animateFloatAsState(abs(need), tween(Motion.SLOW, easing = Motion.Standard), label = "scrim")
    // Keeps its colour while it leaves.
    val tone = remember { arrayOf(colors.scrim) }
    if (need != 0f) tone[0] = if (need < 0f) Color.White else colors.scrim
    val ink = tone[0]
    Box(Modifier.fillMaxSize().drawBehind { if (shown.value > 0f) drawRect(ink, alpha = shown.value) })
}

/** How much to darken a background, or below zero how much to lighten it. Brightness runs from 0 to 1. */
internal fun scrimFor(hero: Float?, hasLogo: Boolean, logo: Float?): Float {
    if (!hasLogo) return NAME_SCRIM
    val front = logo ?: return LOGO_SCRIM / 2
    val behind = hero ?: MIDDLE
    // Away from the marquee, whichever side it is on. Even a dark picture has bright spots, so a little always stays.
    val strength = if (abs(front - behind) >= APART) LOGO_SCRIM / 3 else LOGO_SCRIM
    return if (front >= MIDDLE) strength else -strength
}

@Composable
private fun Marquee(art: StageArt, state: LibraryState, screen: DpSize) {
    val isSingle = LocalSingleScreen.current
    TakeTurns(art, Modifier.fillMaxSize().padding(LocalStageInsets.current), Alignment.Center, grow = 0.96f, contentKey = { it.subject to it.logo?.media }) { shown ->
        BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
            // The lower part of a single screen starts right below, so there the marquee may use what is left.
            val tall = if (isSingle) maxHeight * 0.84f else screen.height * MARQUEE_HEIGHT
            if (shown.logo != null) {
                val context = LocalContext.current
                val painter = remember(shown.logo) { shown.logo.image.asPainter(context) }
                val size = marqueeSize(shown.logo.shape, DpSize(screen.width * MARQUEE_WIDTH, tall), LocalDensity.current.density)
                // The thin lower side everything in Loft has. It also keeps a white marquee apart from a white sky.
                Image(
                    painter, contentDescription = null, Modifier.size(size).offset(y = Size.rim), contentScale = ContentScale.Fit,
                    alpha = LOGO_SIDE, colorFilter = ColorFilter.tint(Loft.colors.scrim),
                )
                Image(painter, contentDescription = nameOf(shown.subject, state), Modifier.size(size), contentScale = ContentScale.Fit)
            } else {
                BigName(shown, state, DpSize(screen.width * NAME_WIDTH, if (isSingle) maxHeight * 0.92f else screen.height * 0.6f))
            }
        }
    }
}

/** As large as [room] allows, but a small picture is never blown up until it turns soft. */
internal fun marqueeSize(picture: IntSize, room: DpSize, density: Float): DpSize {
    val scale = minOf(room.width.value / picture.width, room.height.value / picture.height, SHARP / density)
    return DpSize(Dp(picture.width * scale), Dp(picture.height * scale))
}

/** The name where a marquee would be: as large as it can be in two even lines. */
@Composable
private fun BigName(art: StageArt, state: LibraryState, room: DpSize) {
    val name = nameOf(art.subject, state)
    val display = Loft.type.display
    val styles = remember(display) {
        NameSizes.map { display.copy(fontSize = display.fontSize * it, lineHeight = display.lineHeight * it, lineBreak = LineBreak.Heading) }
    }
    val hue = state.hueOf(art.subject.systemId)
    val color = if (art.hero != null) Color.White else inkOn(facePaper(hue, art.isDark(!Loft.colors.isLight)), hue, WORD_CONTRAST)
    val block = fittingBlock(name, room, styles, mostLines = 2)
    LoftText(block.text, block.style, Modifier.widthIn(max = room.width), color, maxLines = block.lines, align = TextAlign.Center)
}

private fun nameOf(subject: Subject, state: LibraryState): String {
    val entry = state.entry(subject.systemId) ?: return ""
    return subject.gameId?.let { id -> entry.games.firstOrNull { it.id == id }?.title } ?: entry.system.name
}

@Composable
private fun EmptyStage(modifier: Modifier) = Box(modifier.padding(LocalStageInsets.current), Alignment.Center) {
    LoftText(stringResource(R.string.platforms_none), Loft.type.display)
}

/**
 * Follows [value] at once after a single move, but while moves come quickly it waits until they
 * rest, so the stage never flashes through everything a held direction passes.
 */
@Composable
private fun <T> rested(value: T): T {
    var shown by remember { mutableStateOf(value) }
    val lastMove = remember { longArrayOf(0) }
    LaunchedEffect(value) {
        val now = SystemClock.uptimeMillis()
        val isFast = now - lastMove[0] < Motion.REST
        lastMove[0] = now
        if (isFast) delay(Motion.REST)
        shown = value
    }
    return shown
}

/** Shares of the screen. */
private const val MARQUEE_WIDTH = 0.6f
private const val MARQUEE_HEIGHT = 0.45f
private const val NAME_WIDTH = 0.7f

/** Screen pixels for one pixel of a picture, before it looks soft. */
private const val SHARP = 1.6f

/** Steps of the display style. */
private val NameSizes = listOf(2f, 1.7f, 1.4f, 1.15f, 0.9f, 0.7f)

/** How bright a marquee is on average, below or above which it needs help to be seen. */
private const val DARK_LOGO = 0.3f
private const val PALE_LOGO = 0.72f

/** White names are large, so this keeps them readable even on a white background. */
internal const val NAME_SCRIM = 0.48f
private const val LOGO_SCRIM = 0.32f
private const val LOGO_SIDE = 0.5f
private const val APART = 0.45f
private const val MIDDLE = 0.5f
