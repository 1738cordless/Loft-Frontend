package dev.cordless.loft.ui.screens.systems

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.data.catalog.SystemMark
import dev.cordless.loft.ui.components.LocalPageEnds
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.pageFoot
import dev.cordless.loft.ui.components.puffyPanel
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.screens.home.widgets.CornerMark
import dev.cordless.loft.ui.screens.home.widgets.StageName
import dev.cordless.loft.ui.shell.LocalBarsHere
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalUpperPanel
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.delay

private val BadgeSize = 96.dp

/** Starts the keys of system covers and game covers drawn on a shelf. */
internal const val SHELF = "shelf/"
internal const val GAMES = "games/"

@Composable
internal fun SystemsHands(state: LibraryState, actions: LibraryActions, detail: DetailActions, modifier: Modifier) {
    when (state.loading) {
        Loading.Waiting -> LibrarySkeleton(modifier.padding(LocalPageEnds.current))
        Loading.Failed -> Failed(modifier.padding(LocalPageEnds.current))
        Loading.Ready -> if (state.system == null) {
            if (state.hiddenPlatforms.isNotEmpty()) {
                OneThingToDo(
                    R.drawable.ic_eye_off, stringResource(R.string.platforms_hidden_title),
                    stringResource(R.string.platforms_hidden_about), stringResource(R.string.hint_menu),
                    modifier.padding(LocalPageEnds.current), { actions.press(PadAction.Menu) }, R.drawable.ic_list,
                )
            } else NoGames(modifier.padding(LocalPageEnds.current)) { actions.press(PadAction.Open) }
        } else {
            Library(state, actions, detail, modifier)
        }
    }
}

@Composable
private fun Failed(modifier: Modifier) = Column(
    modifier.padding(horizontal = Size.marginHands), Arrangement.spacedBy(Space.x2, Alignment.CenterVertically),
    Alignment.CenterHorizontally,
) {
    LoftText(stringResource(R.string.systems_failed), Loft.type.body, maxLines = 2)
    LoftText(stringResource(R.string.systems_failed_fix), Loft.type.label, color = Loft.colors.textSecondary, maxLines = 2)
}

internal fun ThemeRecipe.libraryOnPicture(isUpper: Boolean, hasArt: Boolean, isWords: Boolean) =
    !isWords && (hasArt || pictureOn(isUpper) != null)

@Composable
private fun Library(state: LibraryState, actions: LibraryActions, detail: DetailActions, modifier: Modifier) {
    val active = LocalHandsActive.current
    val level = state.level
    val covered = Covered(bottom = pageFoot)
    var hasArt by remember { mutableStateOf(false) }
    // Cross protects its own labels; the reading veil would hide the player's artwork.
    val isWords = level == Level.Detail || level == Level.Games && state.isFilteredEmpty(state.openSystemId)
    Box(modifier) {
        HandsGround(state, isWords) { hasArt = it }
        val onPicture = Loft.recipe.libraryOnPicture(LocalUpperPanel.current, hasArt, isWords)
        CompositionLocalProvider(LocalOnPicture provides onPicture) {
        ExpandingLayers(
            open = level == Level.Detail,
            cover = { state.game?.let { actions.places.find(GAMES + it.id) ?: actions.places.find(CROSS + it.id) } },
            base = {
                Levels(state, actions, active, covered)
            },
            top = {
                Box(if (LocalSingleScreen.current) Modifier.padding(covered.padding) else Modifier.padding(top = Size.titleRoom)) {
                    GameDetailHands(state, detail, active && level == Level.Detail, actions::finish)
                }
            },
        )
        }
        Box(Modifier.fillMaxSize().padding(covered.padding)) { PlaceBadge(state) }
    }
}

/** A Cross can share the platform layer. Change pages for a new wheel, not a new cover. */
internal fun LibraryState.platformPage() = shelfView to
    (if (level != Level.Systems && gamesInShelfCross) openSystemId else null)

/** Back keeps the outgoing games on their own shelf until the fold has finished. */
internal fun LibraryState.gamePage() = gamesView(openSystemId) to openSystemId

/** The shelf of systems, and the open system growing out of its cover. */
@Composable
private fun Levels(state: LibraryState, actions: LibraryActions, active: Boolean, covered: Covered) {
    val places = actions.places
    val openId = state.openSystemId
    val onShelf = state.level == Level.Systems
    // The large cards of the shelf stay clear of the clock where it lies over them.
    val shelfCovered = if (LocalBarsHere.current && !LocalSingleScreen.current) covered.copy(top = Size.titleRoom) else covered
    ExpandingLayers(
        open = !onShelf && !state.gamesInShelfCross,
        cover = { places.find(SHELF + openId) ?: places.find(CROSS + openId) },
        modifier = Modifier.filedIn(places, CoverPlaces.AREA),
        base = {
            TakeTurns(state.platformPage(), Modifier.fillMaxSize()) { (view, gamesId) ->
                if (view == LibraryView.Cross) {
                    val here = if (gamesId == null) onShelf else state.level == Level.Games && gamesId == openId
                    CrossView(state, actions, active && here, gamesId)
                } else {
                    ShelfView(systemItems(state, actions), view == LibraryView.Grid, state.prefs.shelf, places, active && onShelf, shelfCovered)
                }
            }
        },
        top = {
            TakeTurns(state.gamePage(), Modifier.fillMaxSize()) { (view, id) ->
                val look = state.prefs.of(id).look
                val here = active && state.level == Level.Games && id == openId
                if (state.isFilteredEmpty(id)) {
                    CompositionLocalProvider(LocalHandsActive provides here) {
                        NoneToShow(state.prefs.of(id).show, Modifier.fillMaxSize().padding(covered.padding)) { actions.press(PadAction.Open) }
                    }
                } else if (view == LibraryView.Cross) {
                    CrossView(state, actions, here, id)
                } else {
                    val aspect = rememberCoverAspect(state, id)
                    ShelfView(gameItems(id, state, actions, aspect), view == LibraryView.Grid, look, places, here, shelfCovered)
                }
            }
        },
    )
}

internal fun systemItems(
    state: LibraryState,
    actions: LibraryActions,
    onColumns: (Int) -> Unit = { state.systemColumns = it },
): ShelfItems {
    val systems = state.systems
    return ShelfItems(
        name = "systems",
        group = SHELF,
        count = systems.size,
        focus = state.systemIndex,
        aspect = SYSTEM_ASPECT,
        idOf = { systems[it].system.id },
        titleOf = { systems[it].system.name },
        onFocus = { actions.dragToSystem(systems[it].system.id) },
        onTap = { actions.tapSystem(systems[it].system.id) },
        onHold = { actions.holdSystem(systems[it].system.id) },
        onColumns = onColumns,
        hueOf = { state.hueOf(systems[it].system.id) },
        rimOf = { cardRim(systems[it].system, state.dressOf(systems[it].system)) },
        spotlight = true,
    ) { index, size ->
        val system = systems[index].system
        SystemCover(system, state.dressOf(system), size)
    }
}

internal fun gameItems(
    systemId: String,
    state: LibraryState,
    actions: LibraryActions,
    /** The shape of its cards, see [rememberCoverAspect]. */
    aspect: Float,
    onColumns: (Int) -> Unit = { state.gameColumns = it },
): ShelfItems {
    val games = state.games(systemId)
    // One shape for all, or to each game the shape of its own art.
    val isOne = state.prefs.of(systemId).look.shape != CoverShape.Box
    // On a shelf that gathers games each one keeps the colour and the mark of its own platform.
    fun platformOf(index: Int) = state.platformOf(systemId, games[index])
    fun hueOf(index: Int) = state.hueOf(platformOf(index)?.id ?: systemId)
    return ShelfItems(
        name = "games/$systemId",
        group = GAMES,
        count = games.size,
        focus = state.gameIndex(systemId),
        aspect = aspect,
        idOf = { games[it].id },
        titleOf = { games[it].title },
        onFocus = { actions.dragToGame(systemId, games[it].id) },
        onTap = { actions.tapGame(systemId, games[it]) },
        onHold = { actions.holdGame(systemId, games[it]) },
        onColumns = onColumns,
        hueOf = ::hueOf,
        shapeOf = { if (isOne) null else rememberArt(games[it].id, GameArt).firstOrNull()?.aspect },
    ) { index, size ->
        val game = games[index]
        val platform = platformOf(index)
        GameCover(game, platform?.shortName.orEmpty(), hueOf(index), size, mark = platform?.let { state.dressOf(it).mark } ?: SystemMark.Controller, isWhole = isOne)
        val marks = state.marksOf(game)
        if (marks.isNotEmpty()) marks.words(LocalContext.current)?.let { VersionPlate(it, if (state.isFavourite(game)) size.width - Size.iconMd else size.width) }
        if (state.carried == game.id) CornerMark(R.drawable.ic_move, Alignment.TopEnd, size = Size.iconMd) else if (state.isFavourite(game)) FavouriteBadge()
    }
}

/** Tells the player where they are while a held direction flies through a long list. */
@Composable
private fun BoxScope.PlaceBadge(state: LibraryState) {
    val mark = state.badge
    val around = state.badgeAround
    var last by remember { mutableStateOf("") }
    var lastAround by remember { mutableStateOf<Pair<String?, String?>?>(null) }
    val shown by animateFloatAsState(if (mark != null) 1f else 0f, Motion.fast(), label = "badge")
    LaunchedEffect(mark, state.gameIndex(state.openSystemId), state.systemIndex) {
        if (mark == null) return@LaunchedEffect
        last = mark
        lastAround = around
        // Letting go sends no event, so the badge leaves once focus has rested for a moment.
        delay((if (around != null) Motion.SLOW * 2 else Motion.SLOW).toLong())
        state.hideBadge()
    }
    if (shown == 0f && mark == null) return
    val sides = if (mark != null) around else lastAround
    Row(
        Modifier.align(Alignment.Center).graphicsLayer { alpha = shown }.height(BadgeSize).puffyPanel(Radius.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (sides != null) Aside(sides.first)
        Box(Modifier.size(BadgeSize), Alignment.Center) { StageName(mark ?: last, BadgeSize, largest = 60, lines = 1) }
        if (sides != null) Aside(sides.second)
    }
}

/** The letter one more press leads to. */
@Composable
private fun Aside(letter: String?) = Box(Modifier.size(Size.touch, BadgeSize), Alignment.Center) {
    letter?.let { LoftText(it, Loft.type.title, color = Loft.colors.textMuted) }
}
