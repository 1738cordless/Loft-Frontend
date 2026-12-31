package dev.cordless.loft.ui.screens.setup

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.OnScene
import dev.cordless.loft.ui.components.PlatformCard
import dev.cordless.loft.ui.components.RaisedMark
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.Well
import dev.cordless.loft.ui.components.consoleOf
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.innerRadius
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.rimOf
import dev.cordless.loft.ui.components.tileFrame
import dev.cordless.loft.ui.screens.home.widgets.MarkTile
import dev.cordless.loft.ui.screens.systems.cardRadius
import dev.cordless.loft.ui.screens.systems.icon
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues
import java.text.NumberFormat

/** The stage: the wordmark, then what the focused box means, then the platforms as they arrive. */
@Composable
internal fun SetupStage(screen: SetupScreen, modifier: Modifier) {
    OnScene(screen.tint ?: Loft.colors.accent, modifier) { TakeTurns(screen.sight, Modifier.fillMaxSize(), Alignment.Center, contentKey = { it.page.scene }) { sight ->
        when (sight.page.scene) {
            Scene.Wordmark -> WelcomeStage(plays = screen.isNew) { screen.isNew = false }
            Scene.Arriving -> remember { screen.show }?.let { Arriving(it) }
            Scene.Library -> StageRoom {
                val found = remember(sight.state.found) { inOrderOf(screen.lastArrived, sight.state.found) }
                SystemGrid(found, found.size, showGames = true, arrives = false)
            }
            Scene.FolderNames -> StageRoom {
                val names = sight.state.folderNames.filter { it.shortName.length <= LONGEST_NAME }.take(MOST_NAMES)
                if (LocalSingleScreen.current) {
                    LoftText(names.take(MOST_IN_A_LINE).joinToString(", ") { it.shortName }, Loft.type.body, Modifier.widthIn(max = 560.dp), maxLines = 2, align = TextAlign.Center)
                } else SystemGrid(names, names.size, showGames = false, arrives = false)
            }
            Scene.Help -> Help(screen, sight)
        }
    } }
}

private enum class Scene { Wordmark, Help, Arriving, Library, FolderNames }

private val SetupPage.scene
    get() = when (this) {
        SetupPage.Welcome -> Scene.Wordmark
        SetupPage.Scan -> Scene.Arriving
        SetupPage.Done -> Scene.Library
        SetupPage.Empty -> Scene.FolderNames
        else -> Scene.Help
    }

private const val LONGEST_NAME = 7
private const val MOST_NAMES = 18
private const val MOST_IN_A_LINE = 12

@Composable
private fun StageRoom(content: @Composable () -> Unit) {
    val margin = if (LocalSingleScreen.current) Size.marginHands else Size.marginStage
    Box(
        Modifier.fillMaxSize().padding(LocalStageInsets.current).padding(horizontal = margin, vertical = if (LocalSingleScreen.current) Space.x2 else Space.x4),
        Alignment.Center,
    ) { content() }
}

/** What the box in focus is and does. */
@Composable
private fun Help(screen: SetupScreen, sight: SetupSight) = StageRoom {
    val single = LocalSingleScreen.current
    val focused = sight.items.firstOrNull { it.id == screen.list.focused?.id } ?: sight.items.first()
    val colors = Loft.colors
    TakeTurns(focused, Modifier.fillMaxSize(), Alignment.Center, contentKey = { it.id }) { item ->
        val hue = hueOf(item.id)
        Column(
            Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x2, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            if (!single) {
                MarkTile(item.icon ?: R.drawable.ic_folder, hue, Picture, Modifier.padding(bottom = Space.x4))
            }
            // On a single screen the box right below already says its name.
            if (!single) LoftText(item.label.get(), Loft.type.display, align = TextAlign.Center, maxLines = 2)
            LoftText(
                item.about?.get().orEmpty(), if (single) Loft.type.body else Loft.type.headline, Modifier.widthIn(max = if (single) 560.dp else 400.dp),
                colors.textSecondary, maxLines = 3, align = TextAlign.Center,
            )
        }
    }
}

private val Picture = 148.dp

@Composable
private fun Arriving(show: ScanShow) = StageRoom {
    SystemGrid(show.arrived, maxOf(show.slots, show.arrived.size, FIRST_SLOTS), showGames = false, arrives = true, fillsRows = !show.knowsSlots)
}

private const val FIRST_SLOTS = 5
private val LargestTile = 128.dp

/** Platforms as squares, as large as the room allows. Places still to come are outlines. */
@Composable
private fun SystemGrid(systems: List<FoundSystem>, slots: Int, showGames: Boolean, arrives: Boolean, fillsRows: Boolean = false) = BoxWithConstraints(
    Modifier.fillMaxSize(), Alignment.Center,
) {
    val fit = fitTiles(slots, maxWidth.value, maxHeight.value, Space.x3.value, LargestTile.value)
    val side = fit.side.dp
    val line = Loft.colors.gridOutline
    Column(verticalArrangement = Arrangement.spacedBy(Space.x3)) {
        // While nobody knows how many will come, a row with one lonely outline in it would look broken.
        val shown = if (fillsRows) (slots + fit.columns - 1) / fit.columns * fit.columns else slots
        (0 until shown).chunked(fit.columns).forEach { places ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.x3)) {
                places.forEach { place ->
                    Box(Modifier.size(side)) {
                        val system = systems.getOrNull(place)
                        if (arrives) {
                            Box(Modifier.fillMaxSize().drawBehind {
                                val wide = Size.edge.toPx()
                                drawRoundRect(
                                    line, Offset(wide / 2, wide / 2), androidx.compose.ui.geometry.Size(size.width - wide, size.height - wide),
                                    CornerRadius(radiusFor(side).toPx()), Stroke(wide), alpha = SLOT,
                                )
                            })
                        }
                        if (system != null) key(system.id) { SystemSquare(system, side, showGames, arrives) }
                    }
                }
            }
        }
    }
}

private const val SLOT = 0.55f
private fun radiusFor(side: Dp) = if (side < Size.feature) Radius.sm else Radius.lg

/** A platform as the tile it will be on its shelf, with how many games there are once that is known. */
@Composable
private fun SystemSquare(system: FoundSystem, side: Dp, showGames: Boolean, arrives: Boolean) {
    val colors = Loft.colors
    val hue = SystemHues[system.hue % SystemHues.size]
    val reduced = Loft.reduceMotion
    val landed = remember { Animatable(if (arrives) 0f else 1f) }
    LaunchedEffect(Unit) { if (landed.value < 1f) landed.animateTo(1f, if (reduced) Motion.fast() else Motion.land()) }
    val isSmall = side < Size.feature
    Box(
        Modifier
            .size(side)
            .graphicsLayer {
                val p = landed.value
                alpha = (p * 4).coerceIn(0f, 1f)
                if (!reduced) translationY = (p - 1f) * Space.x12.toPx()
            }
            .piece(if (consoleOf(system.id) != null) cardRadius(side) else radiusFor(side)),
    ) {
        val console = consoleOf(system.id)
        if (console != null) {
            val rim = rimOf(hue)
            Box(
                Modifier.fillMaxSize().drawBehind { drawRoundRect(rim, cornerRadius = CornerRadius(cardRadius(side).toPx())) }.padding(tileFrame(side))
                    .clip(RoundedCornerShape(innerRadius(cardRadius(side), tileFrame(side)))),
            ) { PlatformCard(console, hue, Modifier.fillMaxSize()) }
            return@Box
        }
        Well(radiusFor(side), tileFrame(side), hue) {
            val named = side >= SmallestWithName && (showGames || !arrives)
            Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                RaisedMark(system.mark.icon, side * 0.42f, Modifier.padding(bottom = Space.x1))
                if (named) {
                    LoftText(
                        if (!showGames) system.shortName
                        else remember(system.games) { NumberFormat.getIntegerInstance().format(system.games) },
                        if (isSmall) Loft.type.caption else Loft.type.headline, Modifier.padding(horizontal = Space.x1),
                    )
                }
            }
        }
    }
}

private val SmallestWithName = 60.dp
