package dev.cordless.loft.ui.shell

import androidx.compose.runtime.collectAsState
import dev.cordless.loft.data.scrape.platformArtId
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.components.ConsoleScene
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.consoleOf
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.screens.home.widgets.artOf
import dev.cordless.loft.ui.screens.home.widgets.longDate
import dev.cordless.loft.ui.screens.systems.rememberFromArt
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.delay

/** What the screens show while nobody uses them. Any press or touch takes it away again. */
@Composable
internal fun RestCover(app: AppContainer, pane: Pane) = AnimatedVisibility(
    app.attention.isResting, enter = fadeIn(tween(Motion.REST_IN)), exit = fadeOut(tween(Motion.BASE)), label = "rest",
) {
    // Both screens count from the same clock, so they always speak of the same picture.
    val turn = rememberTurn()
    if (pane == Pane.Hands) RestHands(app, turn) else RestStage(app, turn)
}

@Composable
private fun rememberTurn(): Int {
    var turn by remember { mutableIntStateOf((System.currentTimeMillis() / Motion.REST_EACH).toInt()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Motion.REST_EACH - System.currentTimeMillis() % Motion.REST_EACH)
            turn = (System.currentTimeMillis() / Motion.REST_EACH).toInt()
        }
    }
    return turn
}

/** Everything of the player's that has a wide picture, in an order that looks like none. */
@Composable
private fun rememberPictures(): List<String> = rememberFromArt(nothing = emptyList()) { all ->
    all.keys.filter { it.kind == MediaKind.Hero }.map { it.gameId }.sortedBy { (it.hashCode() * 31L).mod(9973) }
}

@Composable
private fun RestStage(app: AppContainer, turn: Int) {
    val pictures = rememberPictures()
    Box(Modifier.fillMaxSize().background(Loft.colors.bgBase)) {
        if (pictures.isEmpty()) Consoles(app, turn) else {
            Crossfade(pictures[turn.mod(pictures.size)], Modifier.fillMaxSize(), tween(Motion.REST_IN), "rest picture") { id -> Wandering(id) }
        }
        Clock(app, onPicture = pictures.isNotEmpty())
    }
}

/** A picture that comes a little closer for as long as it is shown. */
@Composable
private fun Wandering(id: String) {
    val reduced = Loft.reduceMotion
    val near = remember { Animatable(0f) }
    LaunchedEffect(Unit) { if (!reduced) near.animateTo(1f, tween(Motion.REST_EACH.toInt() + Motion.REST_IN, easing = LinearEasing)) }
    Box(Modifier.fillMaxSize()) {
        LibraryPicture(
            id, listOf(MediaKind.Hero),
            Modifier.fillMaxSize().graphicsLayer {
                val s = 1.02f + 0.07f * near.value
                scaleX = s
                scaleY = s
            },
            ContentScale.Crop,
        ) {}
        Box(Modifier.fillMaxSize().drawBehind { drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.1f), 0.5f to Color.Black.copy(alpha = 0.18f), 1f to Color.Black.copy(alpha = 0.72f))) })
        if (artOf(id, listOf(MediaKind.Logo)) != null) BoxWithConstraints(Modifier.fillMaxSize().padding(Space.x8), Alignment.BottomEnd) {
            LibraryPicture(id, listOf(MediaKind.Logo), Modifier.size(maxWidth * 0.24f, maxHeight * 0.2f)) {}
        }
    }
}

/** Without pictures the consoles of the library take turns. */
@Composable
private fun Consoles(app: AppContainer, turn: Int) {
    val snapshot by app.library.snapshot.collectAsState()
    val games = snapshot?.entries.orEmpty().map { it.system.id }.filter { consoleOf(it) != null }.ifEmpty { listOf("switch2") }
    Crossfade(games[turn.mod(games.size)], Modifier.fillMaxSize(), tween(Motion.REST_IN), "rest console") { id ->
        ConsoleScene(Loft.colors.accent, consoleOf(id), R.drawable.ic_controller)
    }
}

@Composable
private fun Clock(app: AppContainer, onPicture: Boolean) {
    val status = app.status
    val single = LocalSingleScreen.current
    val type = Loft.type
    val figures = with(LocalDensity.current) { (if (single) 84.dp else 104.dp).toSp() }
    val face = type.display.copy(fontSize = figures, lineHeight = figures)
    val ink = if (onPicture) Color.White else Loft.colors.textPrimary
    val soft = if (onPicture) Color.White.copy(alpha = 0.86f) else Loft.colors.textSecondary
    Box(Modifier.fillMaxSize().padding(horizontal = Size.marginStage, vertical = Space.x6), if (onPicture) Alignment.BottomStart else Alignment.CenterStart) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.x1)) {
            Row {
                LoftText(status.time.substringBefore(' '), face, Modifier.alignByBaseline(), ink)
                status.time.substringAfter(' ', "").takeIf { it.isNotEmpty() }?.let { LoftText(it, type.display, Modifier.alignByBaseline().padding(start = Space.x3), soft) }
            }
            LoftText(longDate(status), type.headline, color = soft)
        }
    }
}

/** The lower screen goes dark but for one quiet line, which never stays in one place for long. */
@Composable
private fun RestHands(app: AppContainer, turn: Int) {
    val pictures = rememberPictures()
    Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black) }) {
        Crossfade(turn, Modifier.fillMaxSize(), tween(Motion.REST_IN), "rest words") { shown ->
            val name = pictures.takeIf { it.isNotEmpty() }?.let { nameOf(app, it[shown.mod(it.size)]) }
            Box(Modifier.fillMaxSize().padding(Space.x12), RestPlaces[shown.mod(RestPlaces.size)]) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.x1)) {
                    if (name != null) LoftText(name, Loft.type.headline, color = Color.White.copy(alpha = 0.7f), maxLines = 2)
                    LoftText(stringResource(R.string.rest_wake), Loft.type.label, color = Color.White.copy(alpha = 0.5f))
                }
            }
        }
    }
}

private fun nameOf(app: AppContainer, id: String): String? =
    app.library.index.value?.game(id)?.title ?: app.library.systems.firstOrNull { platformArtId(it.id) == id }?.name

private val RestPlaces = listOf(BiasAlignment(0f, 0f), BiasAlignment(-0.5f, 0.6f), BiasAlignment(0.5f, -0.4f), BiasAlignment(-0.4f, -0.7f), BiasAlignment(0.4f, 0.8f))
