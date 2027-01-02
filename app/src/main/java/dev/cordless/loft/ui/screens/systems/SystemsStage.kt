package dev.cordless.loft.ui.screens.systems

import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import coil3.compose.asPainter
import dev.cordless.loft.R
import dev.cordless.loft.core.settings.MarqueePlace
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.data.scrape.CachedMedia
import dev.cordless.loft.data.scrape.MediaCache
import dev.cordless.loft.data.scrape.MediaKey
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.data.scrape.platformArtId
import dev.cordless.loft.ui.components.ConsoleScene
import dev.cordless.loft.ui.components.HidesGround
import dev.cordless.loft.ui.components.LocalIsLowest
import dev.cordless.loft.ui.components.LocalSceneFoot
import dev.cordless.loft.ui.components.LocalTravel
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PageTurn
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.alignment
import dev.cordless.loft.ui.components.asName
import dev.cordless.loft.ui.components.calmWidth
import dev.cordless.loft.ui.components.consoleOf
import dev.cordless.loft.ui.components.fill
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.screens.home.widgets.MarqueeScene
import dev.cordless.loft.ui.screens.home.widgets.alignment
import dev.cordless.loft.ui.screens.home.widgets.beside
import dev.cordless.loft.ui.screens.home.widgets.words
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalUpperPanel
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.shell.LocalStageReach
import dev.cordless.loft.ui.shell.reachBelow
import dev.cordless.loft.ui.theme.InLight
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.lightFor
import kotlin.math.abs
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

/** What the stage is about: a platform, or one of its games. */
internal data class Subject(val systemId: String, val gameId: String?) {
    val artId: String get() = gameId ?: platformArtId(systemId)
}

/**
 * The top screen: a background from edge to edge and the marquee in the middle, nothing else. Without a
 * marquee the name is set large in its place; without a background the platform's own paper fills in.
 */
@Composable
internal fun SystemsStage(state: LibraryState, modifier: Modifier) {
    if (state.loading != Loading.Ready) return Box(modifier)
    val subject = subjectOf(state) ?: return EmptyStage(modifier, state.hiddenPlatforms.isNotEmpty())
    BoxWithConstraints(modifier) {
        val reach = LocalStageReach.current
        val size = with(LocalDensity.current) { IntSize(maxWidth.roundToPx(), (maxHeight + reach).roundToPx()) }
        val look = state.lookOf(subject)
        val enabled = look.destination != MarqueeScreen.Off
        val here = look.destination.shows(LocalUpperPanel.current, LocalSingleScreen.current, stage = true)
        val art = rememberStageArt(state, subject, look.copy(marquee = here), size, warmNeighbours = true)
        // Everything travels the way the player does: to the right, and the next one comes in from the right.
        val places = remember { intArrayOf(0, 0) }
        val travel = remember { { if (places[1] < places[0]) -1 else 1 } }
        if (art != null) {
            val at = state.placeOf(art.subject)
            if (at != places[1]) {
                places[0] = places[1]
                places[1] = at
            }
            CompositionLocalProvider(LocalTravel provides travel) { Ground(art, state, reach) }
            val foreground = if (enabled) here else art.logo == null
            if (foreground) Scrim(art, reach)
            // Tie the numbers to the artwork on screen, not a newer selection still loading.
            val id = art.subject.gameId
            val view = state.gamesView(state.openSystemId)
            val stats = id != null && state.level != Level.Systems && when (view) {
                LibraryView.Cross -> !LocalSingleScreen.current
                LibraryView.Carousel -> state.prefs.of(state.openSystemId).look.showPlaytime
                LibraryView.Grid -> false
            }
            val reserve = if (stats) Size.hintRow else 0.dp
            val room = DpSize(maxWidth, (maxHeight - reserve).coerceAtLeast(0.dp))
            if (foreground) Box(Modifier.fillMaxSize().padding(bottom = reserve)) {
                Marquee(art, state, room, travel)
            }
            if (stats && id != null) {
                CrossPlayStats(
                    state.playOf(id), Modifier.align(Alignment.BottomCenter).padding(LocalStageInsets.current).padding(bottom = Space.x2),
                )
            }
        }
    }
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
private class StageArt(val subject: Subject, val hero: LoadedArt?, val logo: LoadedArt?, val size: IntSize) {
    /** Equal for two subjects that look the same from behind, so nothing fades between them. */
    val ground: Any get() = hero?.let { it.media.path to it.media.addedAt } ?: (subject.systemId to light)

    /** Without a background the ground itself turns light or dark, whichever the marquee can be seen on. */
    val light: Boolean? get() = if (hero != null) null else lightFor(logo?.media?.brightness)
}

internal data class StageWish(val subject: Subject, val hero: CachedMedia?, val logo: CachedMedia?)

internal fun wish(subject: Subject, look: ShelfLook, all: Map<MediaKey, CachedMedia>) = StageWish(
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
private fun rememberStageArt(state: LibraryState, subject: Subject, look: ShelfLook, size: IntSize, warmNeighbours: Boolean = false): StageArt? {
    val context = LocalContext.current
    val cache = rememberMediaCache()
    val target = rememberFromArt(subject, look.background, look.marquee, nothing = StageWish(subject, null, null)) { wish(subject, look, it) }
    val pace = remember { ArtPace(SystemClock::uptimeMillis) }
    var art by remember(cache) { mutableStateOf<StageArt?>(null) }
    LaunchedEffect(target, size, cache, look.background) {
        if (size.width <= 0 || size.height <= 0) return@LaunchedEffect
        pace.await(subject.artId)
        awaitStageSelection { subjectOf(state) == subject }
        if (cache == null) {
            art = StageArt(subject, null, null, size)
            return@LaunchedEffect
        }
        if (wish(subject, look, cache.state.value) != target) return@LaunchedEffect
        val next = readBoth(context, cache, target, size, art)
        ensureActive()
        // Input or a new crop can reach the model before Compose has cancelled this effect.
        awaitStageSelection { subjectOf(state) == subject }
        if (wish(subject, look, cache.state.value) != target) return@LaunchedEffect
        art = next
        next.hero?.media?.let { cache.markUsed(it.gameId, it.kind) }
        next.logo?.media?.let { cache.markUsed(it.gameId, it.kind) }
        if (!warmNeighbours || !look.background) return@LaunchedEffect
        // Only when the player rests here, so a held direction never reads art it flies past.
        delay(Motion.SLOW.toLong())
        // Keep preloads inside this effect: a new selection cancels stale decodes.
        val all = cache.state.value
        if (subjectOf(state) != subject) return@LaunchedEffect
        neighboursOf(state).mapNotNull { neighbour -> wish(neighbour, look, all).hero }
            .distinctBy { it.path }.filterNot { it.path == target.hero?.path }
            .forEach { warmArt(context, cache, it, size) }
    }
    return art
}

private suspend fun readBoth(context: Context, cache: MediaCache, wish: StageWish, size: IntSize, previous: StageArt?): StageArt {
    val logoSize = IntSize((size.width * MARQUEE_WIDTH).toInt(), (size.height * MARQUEE_HEIGHT).toInt())
    // Several games can stand on the same platform background. Don't ask Coil to fetch it again.
    val current = previous?.takeIf { it.size == size }
    return coroutineScope {
        val logo = wish.logo?.let { media -> async {
            current?.logo?.takeIf { it.media == media } ?: readArt(context, cache, media, logoSize, fill = false)
        } }
        val hero = wish.hero?.let { media ->
            current?.hero?.takeIf { it.media == media } ?: readArt(context, cache, media, size, fill = true)
        }
        StageArt(wish.subject, hero, logo?.await(), size)
    }
}

/**
 * The new background comes in over the old one, so the light never dips between two pictures. On a shared screen a
 * picture goes on for [reach] behind the cards, so it is one picture from edge to edge.
 */
@Composable
private fun Ground(art: StageArt, state: LibraryState, reach: Dp) {
    PageTurn(art, Modifier.fillMaxSize().reachBelow(reach), over = true, grow = SETTLES_FROM, contentKey = { it.ground }, flat = { it.hero != null }) { shown ->
        if (shown.hero != null) {
            if (shown.hero.isSolid) HidesGround()
            val context = LocalContext.current
            Image(
                remember(shown.hero) { shown.hero.image.asPainter(context, filterQuality = androidx.compose.ui.graphics.FilterQuality.High) }, contentDescription = null,
                Modifier.fillMaxSize(), contentScale = shown.hero.media.framing.fill, alignment = shown.hero.media.framing.alignment,
            )
        } else {
            CompositionLocalProvider(LocalSceneFoot provides reach, LocalIsLowest provides true) { InLight(shown.light) { Wash(shown, state) } }
        }
    }
}

/**
 * The background of the platform or game in front, on the screen with the cards. It takes the place of the theme's own
 * ground, so both screens show the same place. [isCalm] is for a page of words, which needs quieter ground. On a shared
 * screen the stage has already drawn the picture behind the cards too.
 */
@Composable
internal fun HandsGround(state: LibraryState, isCalm: Boolean, onPicture: (Boolean) -> Unit) {
    val subject = subjectOf(state) ?: return
    val look = state.lookOf(subject).copy(marquee = false)
    if (LocalSingleScreen.current) {
        val available = rememberFromArt(subject, look.background, nothing = false) { wish(subject, look, it).hero != null }
        val pace = remember { ArtPace(SystemClock::uptimeMillis) }
        var has by remember { mutableStateOf(available) }
        LaunchedEffect(subject, available) {
            pace.await(subject.artId)
            has = available
            onPicture(available)
        }
        return Calm(has && isCalm)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val size = with(LocalDensity.current) { IntSize(maxWidth.roundToPx(), maxHeight.roundToPx()) }
        val art = rememberStageArt(state, subject, look, size)
        val hero = art?.hero
        // Told only once it is there, so titles never wait on a picture that is still being read.
        LaunchedEffect(hero != null) { onPicture(hero != null) }
        if (art == null) return@BoxWithConstraints
        PageTurn(hero, over = hero != null, contentKey = { it?.let { one -> one.media.path to one.media.addedAt } }, flat = { true }) { shown ->
            if (shown == null) return@PageTurn
            if (shown.isSolid) HidesGround()
            val context = LocalContext.current
            Image(remember(shown) { shown.image.asPainter(context, filterQuality = androidx.compose.ui.graphics.FilterQuality.High) }, contentDescription = null, Modifier.fillMaxSize(), shown.media.framing.alignment, shown.media.framing.fill)
        }
        Calm(hero != null && isCalm)
    }
}

@Composable
private fun Calm(isOn: Boolean) {
    val ground = Loft.colors.bgBase
    val calm by animateFloatAsState(if (isOn) CALM else 0f, Motion.base(), label = "calm")
    Box(Modifier.fillMaxSize().drawBehind { if (calm > 0f) drawRect(ground, alpha = calm) })
}

/** How much of a picture makes way for a page of words. */
private const val CALM = 0.78f

/** The console itself, standing in the light of its own colour. */
@Composable
private fun Wash(art: StageArt, state: LibraryState) {
    val system = state.entry(art.subject.systemId)?.system ?: return
    val dress = state.dressOf(system)
    MarqueeScene { ConsoleScene(dress.hue, consoleOf(system.id), dress.mark.icon) }
}

/** A shade behind the marquee or the name, only as strong as it needs to be read. The rest of the picture keeps all its light. */
@Composable
private fun Scrim(art: StageArt, reach: Dp) {
    val colors = Loft.colors
    val depth = Loft.recipe.shadeScale
    val need = if (art.hero == null) 0f else (scrimFor(art.hero.media.brightness, art.logo != null, art.logo?.media?.brightness) * depth).coerceIn(-DEEPEST, DEEPEST)
    val shown = animateFloatAsState(abs(need), tween(Motion.SLOW, easing = Motion.Standard), label = "scrim")
    // Keeps its colour while it leaves.
    val tone = remember { arrayOf(colors.scrim) }
    if (need != 0f) tone[0] = if (need < 0f) Color.White else colors.scrim
    val ink = tone[0]
    val place = Loft.recipe.marquee.alignment
    Box(Modifier.fillMaxSize().reachBelow(reach).drawBehind {
        if (shown.value <= 0f) return@drawBehind
        val seen = androidx.compose.ui.geometry.Size(size.width, size.height - reach.toPx())
        val block = IntSize((seen.width * MARQUEE_WIDTH).toInt(), (seen.height * MARQUEE_HEIGHT).toInt())
        val at = place.align(block, IntSize(seen.width.toInt(), seen.height.toInt()), layoutDirection)
        val middle = Offset(at.x + block.width / 2f, at.y + block.height / 2f)
        drawRect(
            Brush.radialGradient(0f to ink, 0.45f to ink.copy(alpha = ink.alpha * 0.8f), 1f to ink.copy(alpha = 0f), center = middle, radius = seen.width * 0.52f),
            alpha = shown.value,
        )
    })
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

/** Only the physical panel chosen for the covers draws this layer. Never reuse a previous selection. */
@Composable
internal fun PanelMarquee(id: String, title: String, modifier: Modifier) {
    val media = rememberArt(id, listOf(MediaKind.Logo)).firstOrNull()
    val cache = rememberMediaCache()
    val context = LocalContext.current
    val pace = remember { ArtPace(SystemClock::uptimeMillis) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val pixels = IntSize(constraints.maxWidth, constraints.maxHeight)
        var loaded by remember(cache, media, pixels) { mutableStateOf<LoadedArt?>(null) }
        var unavailable by remember(cache, media, pixels) { mutableStateOf(false) }
        if (media == null || cache == null || unavailable) {
            val block = fittingBlock(title, DpSize(maxWidth, maxHeight), listOf(Loft.type.title, Loft.type.headline, Loft.type.body), mostLines = 2)
            LoftText(block.text, block.style, Modifier.marqueeShade(), Color.White, maxLines = block.lines, align = TextAlign.Center)
            return@BoxWithConstraints
        }
        LaunchedEffect(cache, media, pixels) {
            if (pixels.width <= 0 || pixels.height <= 0) return@LaunchedEffect
            pace.await(id)
            loaded = readArt(context, cache, media, pixels, fill = false)
            unavailable = loaded == null
            if (!unavailable) cache.markUsed(id, MediaKind.Logo)
        }
        val logo = loaded ?: return@BoxWithConstraints
        val size = marqueeSize(logo.shape, DpSize(maxWidth, maxHeight), LocalDensity.current.density)
        LogoFace(logo, size, title)
    }
}

/** A soft black backing tied to the lettering, not to a particular display or backdrop. */
private fun Modifier.marqueeShade() = drawBehind {
    if (size.minDimension <= 0f) return@drawBehind
    val extent = size.width * 0.8f
    val vertical = maxOf(size.height, extent * 0.38f)
    drawContext.canvas.save()
    try {
        drawContext.transform.scale(1f, vertical / extent, center)
        drawCircle(Brush.radialGradient(
            0f to Color.Black.copy(alpha = NAME_SCRIM), 0.46f to Color.Black.copy(alpha = LOGO_SCRIM),
            1f to Color.Transparent, center = center, radius = extent,
        ), radius = extent)
    } finally {
        drawContext.canvas.restore()
    }
}

@Composable
private fun LogoFace(logo: LoadedArt, size: DpSize, description: String?) {
    val context = LocalContext.current
    val painter = remember(logo) { logo.image.asPainter(context) }
    Image(
        painter, contentDescription = null, Modifier.size(size).marqueeShade().offset(y = Size.rim), contentScale = ContentScale.Fit,
        alpha = LOGO_SIDE, colorFilter = ColorFilter.tint(Color.Black),
    )
    Image(painter, contentDescription = description, Modifier.size(size), contentScale = ContentScale.Fit)
}

@Composable
private fun Marquee(art: StageArt, state: LibraryState, screen: DpSize, travel: () -> Int) {
    val isSingle = LocalSingleScreen.current
    val place = Loft.recipe.marquee
    val scale = Loft.recipe.marqueeSize.scale
    val drift = with(LocalDensity.current) { Motion.MarqueeSlide.toPx() }
    TakeTurns(
        art, Modifier.fillMaxSize().padding(LocalStageInsets.current), Alignment.Center, grow = 0.96f,
        way = { Offset(drift * travel(), 0f) }, contentKey = { it.subject to it.logo?.media },
    ) { shown ->
        // Beside the console while that is what stands behind it, and in the middle of a picture.
        val aside = shown.hero == null
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(horizontal = if (aside || place != MarqueePlace.Middle) Size.marginStage else 0.dp), if (aside) place.beside else place.alignment,
        ) {
            // The lower part of a single screen starts right below, so there the marquee may use what is left.
            val tall = (if (isSingle) maxHeight * 0.84f else screen.height * MARQUEE_HEIGHT * if (aside) 1f else scale).coerceAtMost(maxHeight * 0.96f)
            if (shown.logo != null) {
                val size = marqueeSize(shown.logo.shape, DpSize(screen.width * if (aside) calmWidth else (MARQUEE_WIDTH * scale).coerceAtMost(WIDEST), tall), LocalDensity.current.density)
                LogoFace(shown.logo, size, nameOf(shown.subject, state))
            } else {
                BigName(shown, state, aside, DpSize(screen.width * if (aside) calmWidth else NAME_WIDTH, if (isSingle) maxHeight * 0.92f else screen.height * 0.6f))
            }
        }
    }
}

/** Where a subject stands in the line it is part of. */
private fun LibraryState.placeOf(subject: Subject): Int =
    if (subject.gameId == null) systems.indexOfFirst { it.system.id == subject.systemId } else gameIndex(system?.system?.id ?: subject.systemId)

/** As large as [room] allows, but a small picture is never blown up until it turns soft. */
internal fun marqueeSize(picture: IntSize, room: DpSize, density: Float): DpSize {
    val scale = minOf(room.width.value / picture.width, room.height.value / picture.height, SHARP / density)
    return DpSize(Dp(picture.width * scale), Dp(picture.height * scale))
}

/** The name where a marquee would be: as large as it can be in two even lines. */
@Composable
private fun BigName(art: StageArt, state: LibraryState, aside: Boolean, room: DpSize) {
    val name = nameOf(art.subject, state).asName()
    val display = Loft.type.display
    val styles = remember(display) {
        NameSizes.map { display.copy(fontSize = display.fontSize * it, lineHeight = display.lineHeight * it, lineBreak = LineBreak.Heading) }
    }
    val block = fittingBlock(name, room, styles, mostLines = if (aside) 3 else 2)
    LoftText(
        block.text, block.style, Modifier.widthIn(max = room.width), if (aside) Loft.colors.textPrimary else Color.White, maxLines = block.lines,
        align = Loft.recipe.marquee.words.let { if (aside && it == TextAlign.Center) TextAlign.Start else it },
    )
}

private fun nameOf(subject: Subject, state: LibraryState): String {
    val entry = state.entry(subject.systemId) ?: return ""
    return subject.gameId?.let { id -> entry.games.firstOrNull { it.id == id }?.title } ?: entry.system.name
}

@Composable
private fun EmptyStage(modifier: Modifier, hidden: Boolean) = Box(modifier.padding(LocalStageInsets.current), Alignment.Center) {
    LoftText(stringResource(if (hidden) R.string.platforms_hidden_title else R.string.platforms_none), Loft.type.display)
}

/** A background comes to rest from a little larger than the screen. */
private const val SETTLES_FROM = 1.04f

/** Shares of the screen. */
private const val MARQUEE_WIDTH = 0.6f
private const val MARQUEE_HEIGHT = 0.45f
private const val NAME_WIDTH = 0.7f
private const val WIDEST = 0.78f

/** The strongest shade, so a background never turns into a black or white wall. */
private const val DEEPEST = 0.8f

/** Screen pixels for one pixel of a picture, before it looks soft. */
private const val SHARP = 1.6f

/** Steps of the display style. */
private val NameSizes = listOf(2f, 1.7f, 1.4f, 1.15f, 0.9f, 0.7f)

/** White names are large, so this keeps them readable even on a white background. */
internal const val NAME_SCRIM = 0.48f
private const val LOGO_SCRIM = 0.32f
private const val LOGO_SIDE = 0.5f
private const val APART = 0.45f
private const val MIDDLE = 0.5f
