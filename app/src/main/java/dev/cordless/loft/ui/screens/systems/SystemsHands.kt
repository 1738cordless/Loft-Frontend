package dev.cordless.loft.ui.screens.systems

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RowListState
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.puffyPanel
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.delay

/** Room for one headline and its chip. */
internal val HandsHeader = 36.dp
private val BadgeSize = 96.dp

/** Starts the keys of system covers and game covers drawn on a shelf. */
internal const val SHELF = "shelf/"
internal const val GAMES = "games/"

@Composable
internal fun SystemsHands(
    state: LibraryState,
    actions: LibraryActions,
    detailRows: RowListState,
    launchNote: UiText?,
    modifier: Modifier,
) {
    when (state.loading) {
        // The list is read in a few milliseconds, so anything drawn here would only flash.
        Loading.Waiting -> Box(modifier)
        Loading.Failed -> Failed(modifier)
        Loading.Ready -> if (state.system == null) {
            Column(
                modifier.onTap { actions.press(PadAction.Open) }.padding(horizontal = Size.marginHands),
                Arrangement.spacedBy(Space.x2, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                LoftText(stringResource(R.string.setup_folder), Loft.type.title, maxLines = 2)
                LoftText(stringResource(R.string.pin_empty), Loft.type.label, color = Loft.colors.textSecondary, maxLines = 2)
            }
        } else Library(state, actions, detailRows, launchNote, modifier)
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

@Composable
private fun Library(
    state: LibraryState,
    actions: LibraryActions,
    detailRows: RowListState,
    launchNote: UiText?,
    modifier: Modifier,
) {
    val active = LocalHandsActive.current
    val level = state.level
    Box(modifier) {
        ExpandingLayers(
            open = level == Level.Detail,
            cover = { state.game?.let { actions.places.find(GAMES + it.id) ?: actions.places.find(CROSS + it.id) } },
            paper = Loft.colors.skyNear,
            base = {
                Column(Modifier.fillMaxSize()) {
                    Header(state, actions)
                    Levels(state, actions, active)
                }
            },
            top = { GameDetailHands(state, detailRows, launchNote, active && level == Level.Detail, actions::finish) },
        )
        PlaceBadge(state)
    }
}

/** The shelf of systems, and the open system growing out of its cover. */
@Composable
private fun Levels(state: LibraryState, actions: LibraryActions, active: Boolean) {
    val places = actions.places
    val colors = Loft.colors
    val openId = state.openSystemId
    val onShelf = state.level == Level.Systems
    ExpandingLayers(
        open = !onShelf && !state.gamesInShelfCross,
        cover = { places.find(SHELF + openId) ?: places.find(CROSS + openId) },
        paper = paperFor(state.hueOf(openId), colors),
        modifier = Modifier.filedIn(places, CoverPlaces.AREA),
        base = {
            val view = state.shelfView
            TakeTurns(view, Modifier.fillMaxSize()) {
                if (it == LibraryView.Cross) {
                    CrossView(state, actions, active && (onShelf || state.level == Level.Games && state.gamesInShelfCross))
                } else {
                    ShelfView(systemItems(state, actions), it == LibraryView.Grid, state.prefs.shelf, places, active && onShelf)
                }
            }
        },
        top = {
            val gamesView = state.gamesView(openId)
            // The cross moves between systems by itself; the other views fade from one system to the next.
            val showing = if (gamesView == LibraryView.Cross) null else openId
            TakeTurns(showing to gamesView, Modifier.fillMaxSize()) { (shownId, view) ->
                val id = shownId ?: openId
                val look = state.prefs.of(id).look
                val here = active && state.level == Level.Games && id == openId
                if (view == LibraryView.Cross) {
                    CrossView(state, actions, here)
                } else {
                    ShelfView(gameItems(id, state, actions), view == LibraryView.Grid, look, places, here)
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
    ) { index, size ->
        val system = systems[index].system
        SystemCover(system, state.dressOf(system), size)
    }
}

internal fun gameItems(
    systemId: String,
    state: LibraryState,
    actions: LibraryActions,
    onColumns: (Int) -> Unit = { state.gameColumns = it },
): ShelfItems {
    val games = state.games(systemId)
    val system = state.entry(systemId)?.system
    val hue = state.hueOf(systemId)
    return ShelfItems(
        name = "games/$systemId",
        group = GAMES,
        count = games.size,
        focus = state.gameIndex(systemId),
        aspect = system?.coverAspect ?: 1f,
        idOf = { games[it].id },
        titleOf = { games[it].title },
        onFocus = { actions.dragToGame(systemId, games[it].id) },
        onTap = { actions.tapGame(games[it]) },
        onHold = { actions.holdGame(games[it]) },
        onColumns = onColumns,
        hueOf = { hue },
    ) { index, size ->
        val game = games[index]
        GameCover(game, system?.shortName.orEmpty(), hue, size)
        if (state.isFavourite(game)) FavouriteBadge()
    }
}

@Composable
private fun Header(state: LibraryState, actions: LibraryActions) {
    val colors = Loft.colors
    val onShelf = state.level == Level.Systems
    val name = if (onShelf) stringResource(R.string.place_systems) else state.entry(state.openSystemId)?.system?.name.orEmpty()
    val order = if (onShelf) state.prefs.sort.label else state.prefs.of(state.openSystemId).sort.label
    val view = if (onShelf) state.shelfView else state.gamesView(state.openSystemId)
    Row(
        Modifier.fillMaxWidth().height(HandsHeader).padding(start = Size.marginHands, end = Space.x1),
        Arrangement.spacedBy(Space.x3), Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), Arrangement.spacedBy(Space.x3), Alignment.CenterVertically) {
            TakeTurns(name to onShelf, Modifier.weight(1f, fill = false), Alignment.CenterStart) { (title, isRoot) ->
                Row(
                    if (isRoot) Modifier else Modifier.onTap { actions.press(PadAction.Back) },
                    Arrangement.spacedBy(Space.x2), Alignment.CenterVertically,
                ) {
                    if (!isRoot) LoftIcon(R.drawable.ic_caret_left, size = Size.iconXs, tint = colors.textMuted)
                    LoftText(title, Loft.type.headline)
                }
            }
            Box(Modifier.background(colors.bgRaised, Shapes.md).padding(horizontal = Space.x2, vertical = Space.x1)) {
                LoftText(stringResource(order), Loft.type.label, color = colors.textSecondary)
            }
        }
        Box(Modifier.size(Size.touch, HandsHeader).onTap { actions.press(PadAction.Menu) }, Alignment.Center) {
            LoftIcon(view.icon, tint = colors.textSecondary, description = stringResource(R.string.hint_customize))
        }
    }
}

/** Tells the player where they are while a held direction flies through a long list. */
@Composable
private fun BoxScope.PlaceBadge(state: LibraryState) {
    val mark = state.badge
    var last by remember { mutableStateOf("") }
    val shown by animateFloatAsState(if (mark != null) 1f else 0f, Motion.fast(), label = "badge")
    LaunchedEffect(mark, state.gameIndex(state.openSystemId), state.systemIndex) {
        if (mark == null) return@LaunchedEffect
        last = mark
        // Letting go sends no event, so the badge leaves once focus has rested for a moment.
        delay(Motion.SLOW.toLong())
        state.hideBadge()
    }
    if (shown == 0f && mark == null) return
    Box(
        Modifier.align(Alignment.Center).graphicsLayer { alpha = shown }.size(BadgeSize).puffyPanel(Radius.lg),
        Alignment.Center,
    ) { LoftText(mark ?: last, Loft.type.display) }
}
