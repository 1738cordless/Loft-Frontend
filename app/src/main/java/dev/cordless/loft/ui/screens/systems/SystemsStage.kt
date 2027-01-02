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
    val focus = state.stageFocus() ?: return EmptyStage(modifier, state.hiddenPlatforms.isNotEmpty())
    BoxWithConstraints(modifier) {
        val reach = LocalStageReach.current
        val size = with(LocalDensity.current) { IntSize(maxWidth.roundToPx(), (maxHeight + reach).roundToPx()) }
        val single = LocalSingleScreen.current
        val upper = LocalUpperPanel.current
        val here = focus.look.destination.shows(upper, single, stage = true)
        val art = rememberStageArt(state, focus, here, size, warmNeighbours = true) ?: return@BoxWithConstraints
        val direction = art.direction
        val travel = remember(direction) { { direction } }
        CompositionLocalProvider(LocalTravel provides travel) { Ground(art, state, reach) }
        val destination = art.focus.look.destination
        val foreground = destination == MarqueeScreen.Off || destination.shows(upper, single, stage = true)
        Scrim(art.takeIf { foreground }, reach)
        Marquee(art.takeIf { foreground }, DpSize(maxWidth, maxHeight), travel)
        // Keep both the numbers and the space they occupy with the artwork they belong to.
        TakeTurns(
            art.subject.gameId.takeIf { art.focus.hasStats(single) },
            Modifier.align(Alignment.BottomCenter).padding(LocalStageInsets.current).padding(bottom = Space.x2),
            Alignment.BottomCenter,
        ) { id ->
            if (id != null) CrossPlayStats(state.playOf(id))
        }
    }
}

/** Snapshot the position and lettering with the read. Focus may move again before it finishes. */
internal data class StageFocus(
    val subject: Subject, val title: String, val platform: Int, val game: Int?, val view: LibraryView, val look: ShelfLook,
) {
    fun directionFrom(before: StageFocus): Int = when {
        game == null && before.game != null -> -1
        game != null && before.game == null -> 1
        platform != before.platform -> if (platform < before.platform) -1 else 1
        game != null && before.game != null && game < before.game -> -1
        else -> 1
    }

    fun hasStats(single: Boolean) = subject.gameId != null && when (view) {
        LibraryView.Cross -> !single
        LibraryView.Carousel -> look.showPlaytime
        LibraryView.Grid -> false
    }
}

internal fun LibraryState.stageFocus(): StageFocus? {
    val system = system?.system ?: return null
    if (level == Level.Systems) return StageFocus(Subject(system.id, null), system.name, systemIndex, null, shelfView, prefs.shelf)
    // Collections control layout and routing; each game still brings its own platform's paper.
    val game = game(system.id)
    return StageFocus(Subject(game?.systemId ?: system.id, game?.id), game?.title ?: system.name,
        systemIndex, gameIndex(system.id), gamesView(system.id), prefs.of(system.id).look)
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
private class StageArt(val focus: StageFocus, val hero: LoadedArt?, val logo: LoadedArt?, val size: IntSize, previous: StageArt?) {
    val subject get() = focus.subject
    val direction = previous?.let { focus.directionFrom(it.focus) } ?: 1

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
private fun rememberStageArt(state: LibraryState, focus: StageFocus, marquee: Boolean, size: IntSize, warmNeighbours: Boolean = false): StageArt? {
    val subject = focus.subject
    val look = focus.look.copy(marquee = marquee)
    val context = LocalContext.current
    val cache = rememberMediaCache()
    val target = rememberFromArt(subject, look.background, look.marquee, nothing = StageWish(subject, null, null)) { wish(subject, look, it) }
    val pace = remember { ArtPace(SystemClock::uptimeMillis) }
    var art by remember(cache) { mutableStateOf<StageArt?>(null) }
    LaunchedEffect(target, size, cache, focus, marquee) {
        if (size.width <= 0 || size.height <= 0) return@LaunchedEffect
        pace.await(subject.artId, games = focus.game != null)
        awaitStageSelection { state.stageFocus() == focus }
        if (cache == null) {
            art = StageArt(focus, null, null, size, art)
            return@LaunchedEffect
        }
        if (wish(subject, look, cache.state.value) != target) return@LaunchedEffect
        val next = readBoth(context, cache, focus, target, size, art)
        ensureActive()
        // Input or a new crop can reach the model before Compose has cancelled this effect.
        awaitStageSelection { state.stageFocus() == focus }
        if (wish(subject, look, cache.state.value) != target) return@LaunchedEffect
        art = next
        next.hero?.media?.let { cache.markUsed(it.gameId, it.kind) }
        next.logo?.media?.let { cache.markUsed(it.gameId, it.kind) }
        if (!warmNeighbours || !look.background) return@LaunchedEffect
        // Only when the player rests here, so a held direction never reads art it flies past.
        delay(Motion.SLOW.toLong())
        // Keep preloads inside this effect: a new selection cancels stale decodes.
        val all = cache.state.value
        if (state.stageFocus() != focus) return@LaunchedEffect
        neighboursOf(state).mapNotNull { neighbour -> wish(neighbour, look, all).hero }
            .distinctBy { it.path }.filterNot { it.path == target.hero?.path }
            .forEach { warmArt(context, cache, it, size) }
    }
    return art
}

private suspend fun readBoth(context: Context, cache: MediaCache, focus: StageFocus, wish: StageWish, size: IntSize, previous: StageArt?): StageArt {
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
        StageArt(focus, hero, logo?.await(), size, previous)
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
    val focus = state.stageFocus() ?: return
    if (LocalSingleScreen.current) {
        val subject = focus.subject
        val look = focus.look.copy(marquee = false)
        val available = rememberFromArt(subject, look.background, nothing = false) { wish(subject, look, it).hero != null }
        val pace = remember { ArtPace(SystemClock::uptimeMillis) }
        var has by remember { mutableStateOf(available) }
        LaunchedEffect(subject, available, focus.game != null) {
            pace.await(subject.artId, games = focus.game != null)
            has = available
            onPicture(available)
        }
        return Calm(has && isCalm)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val size = with(LocalDensity.current) { IntSize(maxWidth.roundToPx(), maxHeight.roundToPx()) }
        val art = rememberStageArt(state, focus, false, size)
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
private fun Scrim(art: StageArt?, reach: Dp) {
    val colors = Loft.colors
    val depth = Loft.recipe.shadeScale
    val need = if (art?.hero == null) 0f else (scrimFor(art.hero.media.brightness, art.logo != null, art.logo?.media?.brightness) * depth).coerceIn(-DEEPEST, DEEPEST)
    // A dark logo following a light one crosses clear instead of flipping the shade at full strength.
    val duration = if (Loft.reduceMotion) Motion.FAST else Motion.SLOW
    val shown = animateFloatAsState(need, tween(duration, easing = Motion.Standard), label = "scrim")
    val place = Loft.recipe.marquee.alignment
    Box(Modifier.fillMaxSize().reachBelow(reach).drawBehind {
        val strength = shown.value
        if (strength == 0f) return@drawBehind
        val ink = if (strength < 0f) Color.White else colors.scrim
        val seen = androidx.compose.ui.geometry.Size(size.width, size.height - reach.toPx())
        val block = IntSize((seen.width * MARQUEE_WIDTH).toInt(), (seen.height * MARQUEE_HEIGHT).toInt())
        val at = place.align(block, IntSize(seen.width.toInt(), seen.height.toInt()), layoutDirection)
        val middle = Offset(at.x + block.width / 2f, at.y + block.height / 2f)
        drawRect(
            Brush.radialGradient(0f to ink, 0.45f to ink.copy(alpha = ink.alpha * 0.8f), 1f to ink.copy(alpha = 0f), center = middle, radius = seen.width * 0.52f),
            alpha = abs(strength),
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

internal fun marqueeKey(id: String, logo: CachedMedia?) = id to logo?.let { it.path to it.addedAt }

private class PanelFrame(val id: String, val title: String, val logo: LoadedArt?)

/** The outgoing lettering stays intact until its replacement (logo or fallback name) is ready. */
@Composable
internal fun PanelMarquee(id: String, title: String, modifier: Modifier, onReady: (String) -> Unit = {}) {
    val media = rememberArt(id, listOf(MediaKind.Logo)).firstOrNull()
    val cache = rememberMediaCache()
    val context = LocalContext.current
    val pace = remember { ArtPace(SystemClock::uptimeMillis) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val pixels = IntSize(constraints.maxWidth, constraints.maxHeight)
        var frame by remember(cache) { mutableStateOf<PanelFrame?>(null) }
        LaunchedEffect(cache, id, title, media, pixels) {
            if (pixels.width <= 0 || pixels.height <= 0) return@LaunchedEffect
            pace.await(id)
            val logo = if (cache == null || media == null) null else readArt(context, cache, media, pixels, fill = false)
            ensureActive()
            if (cache?.state?.value?.get(MediaKey(id, MediaKind.Logo)) != media) return@LaunchedEffect
            frame = PanelFrame(id, title, logo)
            onReady(id)
            if (logo != null) cache?.markUsed(id, MediaKind.Logo)
        }
        val room = DpSize(maxWidth, maxHeight)
        TakeTurns(frame, Modifier.fillMaxSize(), Alignment.Center, contentKey = { page ->
            page?.let { marqueeKey(it.id, it.logo?.media) }
        }) { shown ->
            if (shown == null) return@TakeTurns
            val logo = shown.logo
            if (logo == null) {
                val block = fittingBlock(shown.title, room, listOf(Loft.type.title, Loft.type.headline, Loft.type.body), mostLines = 2)
                LoftText(block.text, block.style, Modifier.marqueeShade(), Color.White, maxLines = block.lines, align = TextAlign.Center)
            } else {
                val size = marqueeSize(logo.shape, room, LocalDensity.current.density)
                LogoFace(logo, size, shown.title)
            }
        }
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
private fun Marquee(art: StageArt?, area: DpSize, travel: () -> Int) {
    val isSingle = LocalSingleScreen.current
    val place = Loft.recipe.marquee
    val scale = Loft.recipe.marqueeSize.scale
    val drift = with(LocalDensity.current) { Motion.MarqueeSlide.toPx() }
    TakeTurns(
        art, Modifier.fillMaxSize().padding(LocalStageInsets.current), Alignment.Center, grow = 0.96f,
        way = { Offset(drift * travel(), 0f) }, contentKey = { page ->
            page?.let { marqueeKey(it.subject.artId, it.logo?.media) to (it.hero == null) }
        },
    ) { shown ->
        if (shown == null) return@TakeTurns
        val reserve = if (shown.focus.hasStats(isSingle)) Size.hintRow else 0.dp
        val screen = DpSize(area.width, (area.height - reserve).coerceAtLeast(0.dp))
        // Beside the console while that is what stands behind it, and in the middle of a picture.
        val aside = shown.hero == null
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(bottom = reserve).padding(horizontal = if (aside || place != MarqueePlace.Middle) Size.marginStage else 0.dp), if (aside) place.beside else place.alignment,
        ) {
            // The lower part of a single screen starts right below, so there the marquee may use what is left.
            val tall = (if (isSingle) maxHeight * 0.84f else screen.height * MARQUEE_HEIGHT * if (aside) 1f else scale).coerceAtMost(maxHeight * 0.96f)
            if (shown.logo != null) {
                val size = marqueeSize(shown.logo.shape, DpSize(screen.width * if (aside) calmWidth else (MARQUEE_WIDTH * scale).coerceAtMost(WIDEST), tall), LocalDensity.current.density)
                LogoFace(shown.logo, size, shown.focus.title)
            } else {
                BigName(shown.focus.title, aside, DpSize(screen.width * if (aside) calmWidth else NAME_WIDTH, if (isSingle) maxHeight * 0.92f else screen.height * 0.6f))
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
private fun BigName(title: String, aside: Boolean, room: DpSize) {
    val name = title.asName()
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
