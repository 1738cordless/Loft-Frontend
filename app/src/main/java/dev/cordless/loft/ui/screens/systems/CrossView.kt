package dev.cordless.loft.ui.screens.systems

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.SystemMark
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.LocalPadInUse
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

/**
 * Systems stand on a roof beam and the games of the one in front hang underneath it, lined up with
 * its cover. The beam never moves; the systems slide along it and the games slide up into it.
 */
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
                        coverRadius(plate), onTap = { actions.tapSystem(def.id) }, onLongPress = { actions.holdSystem(def.id) },
                        hue = state.hueOf(def.id),
                    ) { (metrics.plate - Size.frame * 2).let { SystemCover(def, state.dressOf(def), DpSize(it, it)) } }
                }
            }
            Box(Modifier.padding(top = metrics.beam).fillMaxSize().clipToBounds()) {
                TakeTurns(system.system.id, Modifier.fillMaxSize()) { id ->
                    HangingGames(id, state, actions, metrics, this@BoxWithConstraints.maxWidth, onGames = !onSystems)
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
    width: Dp,
    onGames: Boolean,
) {
    val entry = state.entry(systemId) ?: return
    val games = state.games(systemId)
    if (games.isEmpty()) return
    val focus = state.gameIndex(systemId)
    val gap = state.prefs.of(systemId).look.gap
    val aspect = rememberCoverAspect(state, systemId)
    val isOne = state.prefs.of(systemId).look.shape != CoverShape.Box
    val density = LocalDensity.current
    val rowWidth = width - metrics.listStart - Size.marginHands
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val plan = remember(games.size, metrics, rowWidth, gap, maxHeight, density) {
            with(density) {
                GridPlan(
                    count = games.size,
                    columns = 1,
                    cellWidth = rowWidth.toPx(),
                    cellHeight = metrics.rowHeight.toPx(),
                    under = 0f,
                    gapAcross = 0f,
                    gapDown = (gap.dp / 2).toPx(),
                    startX = metrics.listStart.toPx(),
                    padTop = Space.x3.toPx(),
                    padBottom = Space.x2.toPx(),
                    viewport = maxHeight.toPx(),
                )
            }
        }
        CoverField(
            plan, focus, "cross/$systemId", actions.places,
            keyOf = { games[it].id },
            onFocus = { actions.dragToGame(systemId, games[it].id) },
            fadeLine = 0.dp,
        ) { index ->
            val game = games[index]
            val platform = state.platformOf(systemId, game) ?: entry.system
            HangingGame(
                systemId, game, fitted(DpSize(metrics.rowCover * aspect, metrics.rowCover), if (isOne) null else rememberArt(game.id, GameArt).firstOrNull()?.aspect),
                state.hueOf(platform.id), state.dressOf(platform).mark, focused = onGames && index == focus, favourite = state.isFavourite(game), moving = state.carried == game.id, isOne, actions,
            )
        }
    }
}

@Composable
private fun HangingGame(
    shelfId: String,
    game: Game,
    cover: DpSize,
    hue: androidx.compose.ui.graphics.Color,
    mark: SystemMark,
    focused: Boolean,
    favourite: Boolean,
    moving: Boolean,
    isOne: Boolean,
    actions: LibraryActions,
) {
    val colors = Loft.colors
    val shown = focused && LocalPadInUse.current
    val fill by animateColorAsState(
        if (shown) colors.surfaceFocused else colors.surfaceFocused.copy(alpha = 0f), Motion.fast(), label = "row fill",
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
            if (focused) colors.textPrimary else colors.textSecondary,
        )
        if (moving) LoftIcon(R.drawable.ic_move, Modifier.padding(end = Space.x2), Size.iconSm, colors.accent) else if (favourite) {
            LoftIcon(R.drawable.ic_star, Modifier.padding(end = Space.x2), Size.iconXs, colors.accentLamp)
        }
    }
}

/** Starts the keys of covers drawn in the cross. */
internal const val CROSS = "cross/"
