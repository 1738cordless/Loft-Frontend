package dev.cordless.loft.ui.screens.systems

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.SystemMark
import dev.cordless.loft.data.play.GamePlay
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.focusTarget
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** Platforms travel across the top; the selected game stays centered beside its preview. */
@Composable
internal fun CrossView(state: LibraryState, actions: LibraryActions, active: Boolean) {
    val system = state.system ?: return
    val prefs = state.prefs
    val onSystems = state.level == Level.Systems
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val reduced = Loft.reduceMotion
        val shelfSize by animateFloatAsState(prefs.shelf.sizeFraction, Motion.focus(reduced), label = "plate size")
        val metrics = crossMetrics(maxWidth, maxHeight, shelfSize, prefs.of(system.system.id).look.sizeFraction)
        val systems = state.systems
        val plan = remember(systems.size, metrics, prefs.shelf.gap, maxWidth, density) {
            with(density) {
                CarouselPlan(
                    List(systems.size) { 1f }, metrics.plate.toPx(), prefs.shelf.gap.dp.toPx(),
                    metrics.anchor.toPx(), metrics.plateTop.toPx(), maxWidth.toPx(),
                )
            }
        }
        val plate = DpSize(metrics.plate, metrics.plate)
        FocusArea(Modifier.fillMaxSize(), active) {
            Beam(metrics)
            Box(Modifier.fillMaxWidth().height(metrics.beam)) {
                CoverField(
                    plan, state.systemIndex, "cross", actions.places,
                    keyOf = { systems[it].system.id },
                    onFocus = { actions.dragToSystem(systems[it].system.id) },
                ) { index ->
                    val def = systems[index].system
                    val current = index == state.systemIndex
                    CoverTile(
                        CROSS + def.id, actions.places, current, focused = current && onSystems, Resting.Behind,
                        radius = cardRadius(metrics.plate), edgeToEdge = true,
                        onTap = { actions.tapSystem(def.id) }, onLongPress = { actions.holdSystem(def.id) },
                        hue = state.hueOf(def.id),
                    ) { SystemCover(def, state.dressOf(def), plate) }
                }
            }
            Box(Modifier.padding(top = metrics.beam).fillMaxSize().clipToBounds()) {
                TakeTurns(system.system.id, Modifier.fillMaxSize()) { id ->
                    HangingGames(id, state, actions, metrics, onGames = !onSystems)
                }
            }
        }
    }
}

@Composable
private fun Beam(metrics: CrossMetrics) {
    val line = Loft.colors.line
    val mark = Loft.colors.focusRing
    Box(
        Modifier.fillMaxSize().drawBehind {
            val y = metrics.beam.toPx()
            drawRect(line, Offset(0f, y), androidx.compose.ui.geometry.Size(size.width, Size.hairline.toPx()))
            val height = Size.pill.toPx()
            val width = metrics.plate.toPx()
            drawRoundRect(
                mark, Offset(metrics.anchor.toPx() - width / 2, y - height / 2),
                androidx.compose.ui.geometry.Size(width, height), CornerRadius(height / 2),
            )
        },
    )
}

@Composable
private fun HangingGames(
    systemId: String,
    state: LibraryState,
    actions: LibraryActions,
    metrics: CrossMetrics,
    onGames: Boolean,
) {
    val entry = state.entry(systemId) ?: return
    val games = state.games(systemId)
    if (games.isEmpty()) return
    val focus = state.gameIndex(systemId)
    val look = state.prefs.of(systemId).look
    val aspect = rememberCoverAspect(state, systemId)
    val isOne = look.shape != CoverShape.Box
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = Size.marginHands)) {
        val rowWidth = maxWidth * 0.43f
        val plan = remember(games.size, metrics, rowWidth, look.gap, maxHeight, density) {
            with(density) {
                CrossPlan(
                    games.size, rowWidth.toPx(), metrics.rowHeight.toPx(),
                    (look.gap.dp / 2).toPx(), maxHeight.toPx(),
                )
            }
        }
        CoverField(
            plan, focus, "cross/$systemId", actions.places,
            keyOf = { games[it].id },
            onFocus = { actions.dragToGame(systemId, games[it].id) },
            modifier = Modifier.width(rowWidth),
            fadeLine = 0.dp,
        ) { index ->
            val game = games[index]
            val platform = state.platformOf(systemId, game) ?: entry.system
            HangingGame(
                systemId, game, fitted(DpSize(metrics.rowCover * aspect, metrics.rowCover), if (isOne) null else rememberArt(game.id, GameArt).firstOrNull()?.aspect),
                state.hueOf(platform.id), state.dressOf(platform).mark, current = index == focus,
                focused = onGames && index == focus, favourite = state.isFavourite(game), moving = state.carried == game.id, isOne, actions,
            )
        }
        games.getOrNull(focus)?.let { game ->
            CrossGameInfo(state, game, Modifier.padding(start = rowWidth + Space.x4).fillMaxSize(), look.marquee)
        }
    }
}

@Composable
private fun HangingGame(
    shelfId: String,
    game: Game,
    cover: DpSize,
    hue: Color,
    mark: SystemMark,
    current: Boolean,
    focused: Boolean,
    favourite: Boolean,
    moving: Boolean,
    isOne: Boolean,
    actions: LibraryActions,
) {
    val colors = Loft.colors
    val fill by animateColorAsState(
        if (current) colors.surfaceFocused else colors.surfaceFocused.copy(alpha = 0f), Motion.fast(), label = "row fill",
    )
    Row(
        Modifier
            .fillMaxSize()
            .focusTarget(focused, Radius.md, scale = 1f, hue)
            .drawBehind { drawRoundRect(fill, cornerRadius = CornerRadius(Radius.md.toPx())) }
            .onTap(onLongPress = { actions.holdGame(shelfId, game) }) { actions.tapGame(shelfId, game) }
            .padding(horizontal = Space.x1),
        Arrangement.spacedBy(Space.x3),
        Alignment.CenterVertically,
    ) {
        GameCover(game, "", hue, cover, mark = mark, isWhole = isOne, modifier = Modifier.filedIn(actions.places, CROSS + game.id))
        LoftText(
            game.title, Loft.type.body, Modifier.weight(1f),
            if (current) colors.textPrimary else colors.textSecondary,
        )
        if (moving) LoftIcon(R.drawable.ic_move, Modifier.padding(end = Space.x2), Size.iconSm, colors.accent) else if (favourite) {
            LoftIcon(R.drawable.ic_star, Modifier.padding(end = Space.x2), Size.iconXs, colors.accentLamp)
        }
    }
}

/** A bounded, non-interactive preview. The name stays visible until real logo art is ready. */
@Composable
internal fun CrossGameInfo(
    state: LibraryState,
    game: Game,
    modifier: Modifier = Modifier,
    showMarquee: Boolean = true,
) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val room = maxHeight * 0.58f
        val title: @Composable () -> Unit = {
            LoftText(game.title, if (room < Size.touch) Loft.type.headline else Loft.type.title,
                maxLines = if (room < Size.touch) 1 else 2, align = TextAlign.Center)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.x2)) {
            if (showMarquee) {
                LibraryPicture(game.id, listOf(MediaKind.Logo), Modifier.fillMaxWidth().height(room), fallback = title)
            } else title()
            CrossPlayStats(state.playOf(game.id))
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

/** Starts the keys of covers drawn in the cross. */
internal const val CROSS = "cross/"
