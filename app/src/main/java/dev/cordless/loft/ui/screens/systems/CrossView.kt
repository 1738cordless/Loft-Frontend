package dev.cordless.loft.ui.screens.systems

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.data.play.GamePlay
import dev.cordless.loft.data.scrape.platformArtId
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalUpperPanel
import dev.cordless.loft.ui.components.LocalDynamicOutline
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.barSurface
import dev.cordless.loft.ui.components.tileFrame
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn

/** Platforms and their games share one wheel axis. */
@Composable
internal fun CrossView(
    state: LibraryState, actions: LibraryActions, active: Boolean,
    gamesId: String? = state.openSystemId.takeIf { state.level != Level.Systems && state.gamesView(it) == LibraryView.Cross },
) {
    FocusArea(Modifier.fillMaxSize().clipToBounds(), active) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val lane = maxWidth * 0.42f
            val wheel = Modifier.width(lane).fillMaxSize()
            val info = Modifier.padding(start = lane, end = Size.marginHands).fillMaxSize()
            if (gamesId == null) {
                val entry = state.system ?: return@BoxWithConstraints
                val id = entry.system.id
                val look = state.prefs.shelf
                VerticalCovers(systemItems(state, actions), actions.places, look, wheel)
                val totals by key(id) {
                    // Total the whole platform off the UI thread, independent of game filters.
                    produceState<GamePlay?>(null, state, entry) {
                        snapshotFlow {
                            var played = 0L
                            var times = 0
                            for (game in entry.games) {
                                val play = state.playOf(game.id)
                                played += play.played
                                times += play.times
                            }
                            GamePlay(id, times, played)
                        }.flowOn(Dispatchers.Default).collect { value = it }
                    }
                }
                CrossInfo(platformArtId(id), entry.system.name, totals, info, look.destination)
            } else {
                val id = gamesId
                key(id) {
                    val game = state.game(id)
                    if (game == null) {
                        if (state.isFilteredEmpty(id)) {
                            NoneToShow(state.prefs.of(id).show, Modifier.align(Alignment.Center).onCrossPicture()) {
                                actions.press(PadAction.Open)
                            }
                        } else {
                            LoftText(stringResource(R.string.systems_no_games), Loft.type.body,
                                Modifier.align(Alignment.Center).onCrossPicture())
                        }
                    } else {
                        val look = state.prefs.of(id).look
                        val items = gameItems(id, state, actions, rememberCoverAspect(state, id))
                        VerticalCovers(items, actions.places, look, wheel)
                        CrossInfo(game.id, game.title, state.playOf(game.id), info, look.destination)
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalCovers(items: ShelfItems, places: CoverPlaces, look: ShelfLook, modifier: Modifier) {
    val density = LocalDensity.current
    val fraction by animateFloatAsState(look.sizeFraction, Motion.focus(Loft.reduceMotion), label = "cross size")
    BoxWithConstraints(modifier) {
        val aspect = if (items.spotlight) 1f else items.aspect
        // CrossPlan already accounts for the scaled height of each neighbour.
        val gap = minOf(look.shelfGap(items.name, aspect), maxHeight / 20)
        val height = minOf(crossHeight(maxHeight.value, gap.value, fraction).dp, maxWidth * 0.84f / aspect)
        if (height <= 0.dp) return@BoxWithConstraints
        val cell = DpSize(height * aspect, height)
        val plan = remember(items.count, maxWidth, height, gap, maxHeight, density) {
            with(density) {
                CrossPlan(items.count, maxWidth.toPx(), height.toPx(), gap.toPx(), maxHeight.toPx(),
                    neighbourScale = CROSS_SCALE)
            }
        }
        CoverField(plan, items.focus, CROSS + items.name, places, items.idOf, items.onFocus) { index ->
            val current = index == items.focus
            val cover = fitted(cell, items.shapeOf(index))
            val side = minOf(cover.width, cover.height)
            val frame = if (items.spotlight) 0.dp else tileFrame(side)
            val art = if (current && !items.spotlight && LocalDynamicOutline.current) {
                rememberArt(items.idOf(index), GameArt).firstOrNull()?.colour
            } else null
            CoverTile(
                CROSS + items.idOf(index), places, current, current, Resting.Spotlight,
                radius = if (items.spotlight) cardRadius(side) else coverRadius(cover),
                onTap = { items.onTap(index) }, onLongPress = { items.onHold(index) },
                modifier = Modifier.align(Alignment.Center).size(cover),
                hue = art?.let { Color(it).copy(alpha = 1f) } ?: items.hueOf(index),
                frame = frame, edgeToEdge = items.spotlight,
            ) { items.cover(this, index, DpSize(cover.width - frame * 2, cover.height - frame * 2)) }
        }
    }
}

internal const val TITLE_PLATE_ALPHA = 0.92f

/** Protect just the lettering over artwork, not the whole screen. */
@Composable
internal fun Modifier.onCrossPicture(): Modifier = if (!LocalOnPicture.current) this else
    background(Loft.colors.bgRaised.copy(alpha = TITLE_PLATE_ALPHA), RoundedCornerShape(Radius.md))
        .padding(horizontal = Space.x3, vertical = Space.x1)

@Composable
internal fun titleArea(room: DpSize) = if (!LocalOnPicture.current) room else DpSize(
    (room.width - Space.x3 * 2).coerceAtLeast(0.dp), (room.height - Space.x1 * 2).coerceAtLeast(0.dp),
)

internal fun crossStats(play: GamePlay?, artId: String, displayed: String?) = play.takeIf { artId == displayed }

@Composable
private fun CrossInfo(
    artId: String,
    name: String,
    play: GamePlay?,
    modifier: Modifier,
    destination: MarqueeScreen,
) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val room = maxHeight * 0.42f
        val titleWidth = maxWidth
        val here = room > 0.dp && destination.shows(LocalUpperPanel.current, LocalSingleScreen.current, stage = false)
        var displayed by remember(here) { mutableStateOf<String?>(null) }
        // Platform totals arrive asynchronously. Reserve the row so the logo never jumps up.
        val statsHeight = with(LocalDensity.current) {
            maxOf(Loft.type.label.lineHeight.toDp(), Size.iconXs) + Space.x1 * 2
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.x2)) {
            if (destination == MarqueeScreen.Off) {
                val area = titleArea(DpSize(titleWidth, room))
                TakeTurns(name, alignment = Alignment.Center) { title ->
                    val block = fittingBlock(title, area, listOf(Loft.type.title, Loft.type.headline, Loft.type.body), mostLines = 2)
                    LoftText(block.text, block.style, Modifier.onCrossPicture(), maxLines = block.lines)
                }
            } else if (here) {
                PanelMarquee(artId, name, Modifier.fillMaxWidth().height(room)) { displayed = it }
            }
            val stats = crossStats(play, artId, if (here) displayed else artId)
            TakeTurns(stats, Modifier.heightIn(min = statsHeight), Alignment.Center, contentKey = { it?.times to it?.played }) {
                if (it != null) CrossPlayStats(it)
            }
        }
    }
}

internal fun crossTime(play: GamePlay): String {
    val minutes = play.played.coerceAtLeast(0L) / 60_000L
    return if (minutes == 1L) "1 Minute" else "$minutes Minutes"
}

@Composable
internal fun CrossPlayStats(
    play: GamePlay,
    modifier: Modifier = Modifier,
    color: Color = Loft.colors.textPrimary,
) {
    val pill = modifier.barSurface(Size.touch)
        .padding(horizontal = Space.x3, vertical = Space.x1)
    Row(pill, Arrangement.spacedBy(Space.x1), Alignment.CenterVertically) {
        LoftIcon(R.drawable.ic_clock, Modifier, Size.iconXs, color)
        LoftText(crossTime(play), Loft.type.label, color = color)
        LoftIcon(R.drawable.ic_play, Modifier.padding(start = Space.x2), Size.iconXs, color)
        LoftText(play.times.toString(), Loft.type.label, color = color)
    }
}

internal const val CROSS = "cross/"