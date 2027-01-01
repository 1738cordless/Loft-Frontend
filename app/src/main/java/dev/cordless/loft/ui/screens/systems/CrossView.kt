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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.play.GamePlay
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.LocalDynamicOutline
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.tileFrame
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** Only the open collection has a horizontal platform switcher. */
@Composable
internal fun CrossView(state: LibraryState, actions: LibraryActions, active: Boolean) {
    val id = state.system?.system?.id ?: return
    val shelf = state.prefs.shelf
    val systems = systemItems(state, actions)
    FocusArea(Modifier.fillMaxSize().clipToBounds(), active) {
        if (state.level == Level.Systems || state.gamesView(id) != LibraryView.Cross) {
            VerticalCovers(systems, actions.places, shelf, Modifier.fillMaxSize())
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val strip = (maxHeight * 0.22f).coerceAtLeast(Size.touch).coerceAtMost(maxHeight / 3)
                val lane = maxWidth * 0.38f
                PlatformStrip(systems, actions.places, shelf, lane / 2, Modifier.fillMaxWidth().height(strip))
                // Replace the collection as a unit. CoverField already handles its entrance.
                key(id) {
                    Box(Modifier.padding(top = strip).fillMaxSize().clipToBounds()) {
                        val game = state.games(id).getOrNull(state.gameIndex(id))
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
                            VerticalCovers(items, actions.places, look, Modifier.width(lane).fillMaxSize())
                            CrossGameInfo(state, game,
                                Modifier.padding(start = lane, end = Size.marginHands).fillMaxSize(), look.marquee)
                        }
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
        val height = minOf(maxHeight * (0.36f + fraction * 0.16f), maxWidth * 0.84f / aspect)
        if (height <= 0.dp) return@BoxWithConstraints
        val cell = DpSize(height * aspect, height)
        val plan = remember(items.count, maxWidth, height, look.gap, maxHeight, density) {
            with(density) {
                CrossPlan(items.count, maxWidth.toPx(), height.toPx(), look.gap.dp.toPx(), maxHeight.toPx(),
                    neighbourScale = 0.58f)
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

@Composable
private fun PlatformStrip(items: ShelfItems, places: CoverPlaces, look: ShelfLook, anchor: Dp, modifier: Modifier) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        if (maxHeight <= 0.dp) return@BoxWithConstraints
        val side = maxHeight / Motion.FOCUS_SCALE
        val plan = remember(items.count, side, look.gap, anchor, maxWidth, density) {
            with(density) {
                CarouselPlan(List(items.count) { 1f }, side.toPx(), look.gap.dp.toPx(), anchor.toPx(),
                    ((maxHeight - side) / 2).toPx(), maxWidth.toPx())
            }
        }
        CoverField(plan, items.focus, CROSS + "strip", places, items.idOf, items.onFocus) { index ->
            CoverTile(
                CROSS + items.idOf(index), places, index == items.focus, false, Resting.Behind,
                radius = cardRadius(side), edgeToEdge = true,
                onTap = { items.onTap(index) }, onLongPress = { items.onHold(index) },
                hue = items.hueOf(index),
            ) { items.cover(this, index, DpSize(side, side)) }
        }
    }
}

/** Protect just the lettering over artwork, not the whole screen. */
@Composable
private fun Modifier.onCrossPicture(): Modifier = if (!LocalOnPicture.current) this else
    background(Loft.colors.bgRaised.copy(alpha = 0.92f), RoundedCornerShape(Radius.md))
        .padding(horizontal = Space.x3, vertical = Space.x1)

@Composable
internal fun CrossGameInfo(
    state: LibraryState,
    game: Game,
    modifier: Modifier = Modifier,
    showMarquee: Boolean = true,
) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
        val room = maxHeight * 0.42f
        val title: @Composable () -> Unit = {
            val area = if (LocalOnPicture.current) DpSize(maxWidth - Space.x3 * 2, room - Space.x1 * 2)
                else DpSize(maxWidth, room)
            val block = fittingBlock(game.title, area, listOf(Loft.type.title, Loft.type.headline, Loft.type.body), mostLines = 2)
            LoftText(block.text, block.style, Modifier.onCrossPicture(), maxLines = block.lines)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Space.x2)) {
            if (showMarquee && room >= Size.touch) {
                LibraryPicture(game.id, listOf(MediaKind.Logo), Modifier.fillMaxWidth().height(room)) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) { title() }
                }
            } else title()
            val plate = if (LocalOnPicture.current) Loft.colors.bgRaised.copy(alpha = 0.9f)
                else Loft.colors.surfaceFocused.copy(alpha = 0.72f)
            CrossPlayStats(state.playOf(game.id), Modifier.background(plate, CircleShape)
                .padding(horizontal = Space.x3, vertical = Space.x1))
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
    Row(modifier, Arrangement.spacedBy(Space.x1), Alignment.CenterVertically) {
        LoftIcon(R.drawable.ic_clock, Modifier, Size.iconXs, color)
        LoftText(crossTime(play), Loft.type.label, color = color)
        LoftIcon(R.drawable.ic_play, Modifier.padding(start = Space.x2), Size.iconXs, color)
        LoftText(play.times.toString(), Loft.type.label, color = color)
    }
}

internal const val CROSS = "cross/"