package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import dev.cordless.loft.R
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.scrape.MediaKey
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.data.scrape.platformArtId
import dev.cordless.loft.loft
import dev.cordless.loft.ui.components.ConsoleGroup
import dev.cordless.loft.ui.components.ConsoleScene
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.Lift
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.OptionMark
import dev.cordless.loft.ui.components.PlatformCard
import dev.cordless.loft.ui.components.RaisedMark
import dev.cordless.loft.ui.components.Scene
import dev.cordless.loft.ui.components.SmallConsole
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.consoleOf
import dev.cordless.loft.ui.components.innerRadius
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.components.wellEdge
import dev.cordless.loft.ui.screens.home.shelves.Shelf
import dev.cordless.loft.ui.screens.home.widgets.CoverBlock
import dev.cordless.loft.ui.screens.home.widgets.GameLook
import dev.cordless.loft.ui.screens.home.widgets.GlazeBlock
import dev.cordless.loft.ui.screens.home.widgets.InLightOf
import dev.cordless.loft.ui.screens.home.widgets.PictureStore
import dev.cordless.loft.ui.screens.home.widgets.PictureView
import dev.cordless.loft.ui.screens.home.widgets.PosterWords
import dev.cordless.loft.ui.screens.home.widgets.alignment
import dev.cordless.loft.ui.screens.home.widgets.lookOf
import dev.cordless.loft.ui.screens.home.widgets.rememberPicture
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.OnFace
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

@Composable
internal fun WithCoverPictures(pictures: PictureStore, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalCoverPictures provides pictures, content = content)

@Composable
internal fun GameThumb(hue: Color, aspect: Float, size: Dp) {
    val high = min(size, size / aspect)
    BlankGameCover(hue, DpSize(high * aspect, high))
}

/** The art of a game or platform cut to fill a box, or its mark while there is none. */
@Composable
internal fun BoxArt(id: String, icon: Int, kinds: List<MediaKind> = SquareArt) = LibraryPicture(id, kinds, Modifier.fillMaxSize(), ContentScale.Crop) {
    val library = LocalContext.current.loft.library
    val game = library.index.collectAsState().value?.game(id)
    val look = game?.let { library.lookOf(it.systemId) }
    if (look == null) BoxMark(icon) else CoverBlock(game.title, look.hue) {
        if (look.console != null) SmallConsole(look.console, Modifier.fillMaxSize().padding(bottom = Space.x4), isLarge = true)
        else BoxMark(look.icon)
    }
}

@Composable
internal fun BoxMark(icon: Int) = Box(Modifier.fillMaxSize().padding(bottom = Space.x6), Alignment.Center) {
    RaisedMark(icon, Size.iconLg * 2)
}

private val SquareArt = listOf(MediaKind.Cover, MediaKind.Hero)

/** A platform's art in a box: the player's own picture first, then what was fetched, then its mark. */
@Composable
internal fun PlatformArt(system: SystemDef, dress: SystemDress) {
    val pictures = LocalCoverPictures.current
    if (dress.picture == null || pictures == null) {
        val console = consoleOf(system.id) ?: return BoxArt(platformArtId(system.id), dress.mark.icon)
        return LibraryPicture(platformArtId(system.id), SquareArt, Modifier.fillMaxSize(), ContentScale.Crop) {
            // The card is square and its corners are its own, so a box of another shape shows its middle.
            BoxWithConstraints(Modifier.fillMaxSize().clipToBounds(), Alignment.Center) {
                PlatformCard(console, dress.hue, Modifier.requiredSize(max(maxWidth, maxHeight) * if (maxWidth == maxHeight) 1f else 1.1f))
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val (wide, high) = with(LocalDensity.current) { maxWidth.roundToPx() to maxHeight.roundToPx() }
        PictureView(rememberPicture(pictures, dress.picture, wide, high, fill = true) { }, playing = false, Modifier.fillMaxSize())
    }
}

/** A game on the stage: its background from edge to edge and its marquee, or its name while there is none. */
@Composable
internal fun GameScene(gameId: String, title: String, line: String) {
    val library = LocalContext.current.loft.library
    val systemId = library.index.collectAsState().value?.game(gameId)?.systemId
    // Without a background the page keeps the paper of the platform the player came from.
    InLightOf(gameId) {
        if (systemId != null && !hasArt(gameId, MediaKind.Hero)) ShelfPaper(systemId)
        ArtScene(gameId, title, line)
    }
}

/** The paper of a platform or collection, for a page about something that stands on it. */
@Composable
internal fun ShelfPaper(systemId: String) = PlatformPaper(LocalContext.current.loft.library.lookOf(systemId))

@Composable
private fun PlatformPaper(look: GameLook) = ConsoleScene(look.hue, look.console, look.icon)

@Composable
internal fun ArtScene(
    id: String,
    title: String,
    line: String,
    /** Pictures that are only being tried on, in place of the saved ones. */
    background: (@Composable (Modifier) -> Unit)? = null,
    marquee: (@Composable (Modifier) -> Unit)? = null,
) {
    val hasBackground = background != null || hasArt(id, MediaKind.Hero)
    val hasMarquee = marquee != null || hasArt(id, MediaKind.Logo)
    val scrim = Loft.colors.scrim
    if (hasBackground) {
        if (background != null) background(Modifier.fillMaxSize())
        else LibraryPicture(id, listOf(MediaKind.Hero), Modifier.fillMaxSize(), ContentScale.Crop)
        // Words on a picture need a quiet ground; a marquee brings its own.
        if (!hasMarquee) Box(Modifier.fillMaxSize().drawBehind { drawRect(scrim, alpha = 0.5f) })
    }
    // Beside the console, or in the middle of a picture.
    if (!hasBackground && !hasMarquee) return PosterWords(title, line)
    BoxWithConstraints(
        Modifier.fillMaxSize().padding(LocalStageInsets.current).padding(horizontal = Size.marginStage),
        if (hasBackground && hasMarquee) Loft.recipe.marquee.alignment else if (hasBackground) Alignment.Center else Alignment.CenterStart,
    ) {
        if (hasMarquee) {
            val room = Modifier.size(maxWidth * if (hasBackground) 0.6f else 0.42f, maxHeight * 0.62f)
            if (marquee != null) marquee(room) else LibraryPicture(id, listOf(MediaKind.Logo), room)
        } else {
            OnFace {
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x1), Alignment.CenterHorizontally) {
                    LoftText(title, Loft.type.display, maxLines = 3, align = TextAlign.Center)
                    LoftText(line, Loft.type.headline)
                }
            }
        }
    }
}

/** True while there is saved art of this kind. */
@Composable
internal fun hasArt(id: String, kind: MediaKind): Boolean {
    val volume by LocalContext.current.loft.library.artwork.volume.collectAsState()
    val cache = volume?.cache ?: return false
    val all by cache.state.collectAsState()
    return MediaKey(id, kind) in all
}

/** A layout of covers in miniature, with the size and spacing that are set now. */
internal fun layoutMark(view: LibraryView, size: Float, gap: CoverGap) = OptionMark.Drawn { tone, quiet ->
    val side = this.size.minDimension
    val room = side * (0.04f + 0.03f * gap.ordinal)
    fun box(x: Float, y: Float, wide: Float, high: Float, color: Color) =
        drawRoundRect(color, Offset(x, y), DrawSize(wide, high), CornerRadius(minOf(wide, high) * 0.18f))
    when (view) {
        LibraryView.Carousel -> {
            val high = side * (0.52f + 0.24f * size)
            val wide = high * 0.76f
            val low = high * 0.8f
            box((side - wide) / 2, (side - high) / 2, wide, high, tone)
            for (way in listOf(-1, 1)) box((side - wide * 0.8f) / 2 + way * (wide * 0.9f + room), (side - low) / 2, wide * 0.8f, low, quiet)
        }
        LibraryView.Cross -> {
            val cell = side * (0.2f + 0.08f * size)
            val x = side * 0.26f
            val y = (side - cell) / 2 - side * 0.1f
            var at = x - (cell + room) * 2
            while (at < side) {
                if (at + cell > 0 && at != x) box(at, y, cell, cell, quiet)
                at += cell + room
            }
            box(x, y, cell, cell, tone)
            box(x, y + (cell + room), cell, cell, tone.copy(alpha = 0.7f))
            box(x, y + (cell + room) * 2, cell, cell, quiet)
        }
        LibraryView.Grid -> {
            val count = if (size > 0.7f) 2 else if (size > 0.3f) 3 else 4
            val cell = (side - room * (count - 1)) / count
            for (row in 0 until count) for (col in 0 until count) {
                box(col * (cell + room), row * (cell + room), cell, cell, if (row == 0 && col == 0) tone else quiet)
            }
        }
    }
}

/** A card of this shape, width divided by height. */
internal fun shapeMark(aspect: Float) = OptionMark.Drawn { tone, _ ->
    val side = size.minDimension * 0.84f
    val wide = if (aspect >= 1f) side else side * aspect
    val high = wide / aspect
    drawRoundRect(tone, Offset((size.width - wide) / 2, (size.height - high) / 2), DrawSize(wide, high), CornerRadius(side * 0.12f))
}

private enum class Shows { Stage, Scene, Games, Shelf }

/** What the focused box of the platform page changes: the platform's art, its games, or the row of all platforms. */
@Composable
internal fun PlatformPoster(rowId: String?, state: LibraryState, actions: LibraryActions) {
    val isAll = rowId?.startsWith(LibraryMenus.ALL) == true
    val row = rowId?.removePrefix(LibraryMenus.ALL)?.removePrefix(LibraryMenus.ALL)
    // What these boxes change is the top screen itself, so that is what shows.
    val isStage = row in StageRows && (isAll || state.level != Level.Systems)
    val shows = if (isStage) Shows.Stage else if (row !in LookRows) Shows.Scene else if (isAll) Shows.Shelf else Shows.Games
    val entry = state.system
    if (entry == null || (isAll && shows == Shows.Scene)) return LibraryScene(state)
    // A new colour or mark shows here at once, on the same paper the platform has outside its page.
    if (shows == Shows.Scene && !hasArt(platformArtId(entry.system.id), MediaKind.Hero)) {
        val dress = state.dressOf(entry.system)
        PlatformPaper(GameLook(dress.hue, dress.mark.icon, consoleOf(entry.system.id)))
    }
    TakeTurns(shows to entry.system.id, Modifier.fillMaxSize(), Alignment.Center, grow = 0.97f) { (what, id) ->
        if (what == Shows.Stage) {
            SystemsStage(state, Modifier.fillMaxSize())
        } else if (what == Shows.Scene) {
            val system = state.entry(id)?.system ?: return@TakeTurns
            val games = state.entry(id)?.games.orEmpty().size
            Box(Modifier.fillMaxSize()) { ArtScene(platformArtId(id), system.name, pluralStringResource(R.plurals.systems_games, games, games)) }
        } else {
            val insets = LocalStageInsets.current
            FocusArea(Modifier.fillMaxSize().padding(insets).fadeSides(), active = false) {
                val view = if (what == Shows.Shelf) state.shelfView else state.gamesView(id)
                if (view == LibraryView.Cross) {
                    CrossView(state, actions, active = false)
                } else {
                    val items = if (what == Shows.Shelf) systemItems(state, actions) { } else gameItems(id, state, actions, rememberCoverAspect(state, id)) { }
                    val look = if (what == Shows.Shelf) state.prefs.shelf else state.prefs.of(id).look
                    ShelfView(items, view == LibraryView.Grid, look, actions.places, active = false)
                }
            }
        }
    }
}

/** Start on the shelf of platforms: the library in one line. */
@Composable
private fun LibraryScene(state: LibraryState) = LibraryScene(state.platforms.map { it.system.id to it.games.size })

/** [platforms] with how many games each has. The fullest ones stand for the library. */
@Composable
internal fun LibraryScene(platforms: List<Pair<String, Int>>) {
    val games = platforms.sumOf { it.second }
    val front = remember(platforms) { platforms.sortedByDescending { it.second }.mapNotNull { consoleOf(it.first) }.distinct() }
    ConsoleGroup(Loft.colors.accent, front)
    PosterWords(
        pluralStringResource(R.plurals.systems_games, games, games),
        pluralStringResource(R.plurals.menu_platforms, platforms.size, platforms.size),
    )
}

/** The row runs on to both sides, so its ends dissolve instead of being cut. */
private fun Modifier.fadeSides(): Modifier = clipToBounds()
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val share = Space.x12.toPx() / size.width
        val mask = Brush.horizontalGradient(0f to Color.Transparent, share to Color.Black, 1 - share to Color.Black, 1f to Color.Transparent)
        drawRect(mask, blendMode = BlendMode.DstIn)
    }

private val StageRows = setOf("marquee", "place", "background")

private val LookRows = setOf("view", "position", "rowLogo", "size", "gap", "titles", "sort", "show", "marquee", "background", "shape")

/** A cover as one of Loft's cards, for the top of a page. */
@Composable
internal fun CardArt(size: Dp, art: @Composable () -> Unit) {
    val radius = Radius.sm
    val inner = innerRadius(radius, Size.pill)
    Box(Modifier.size(size).piece(radius, Lift.Tile).padding(Size.pill).clip(RoundedCornerShape(inner)).wellEdge(inner)) { art() }
}

/** The background of a game or platform behind the card on top of a page, dark enough for white words. Without one there is nothing. */
@Composable
internal fun CardGround(id: String) {
    if (!hasArt(id, MediaKind.Hero)) return
    val shade = Loft.colors.scrim
    LibraryPicture(
        id, listOf(MediaKind.Hero),
        Modifier.fillMaxSize().drawWithContent {
            drawContent()
            drawRect(Brush.horizontalGradient(listOf(shade.copy(alpha = 0.86f), shade.copy(alpha = 0.3f))))
        },
        ContentScale.Crop,
    ) { }
}
