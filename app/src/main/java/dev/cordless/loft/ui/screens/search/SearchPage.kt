package dev.cordless.loft.ui.screens.search

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.loft
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.ConsoleScene
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.Well
import dev.cordless.loft.ui.components.focusTarget
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.widgets.GameBlock
import dev.cordless.loft.ui.screens.home.widgets.PosterWords
import dev.cordless.loft.ui.screens.home.widgets.SquareArt
import dev.cordless.loft.ui.screens.home.widgets.lookOf
import dev.cordless.loft.ui.screens.systems.GameScene
import dev.cordless.loft.ui.screens.systems.versionWords
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/** Finds a game while its name is typed: keys on the hands, the game on the stage. */
internal class SearchPage(private val app: AppContainer) {
    fun open(back: () -> Unit = {}): PadResult {
        val model = SearchModel(
            onPlay = { game ->
                app.session.dismissPages()
                app.session.playGame(game.id)
            },
            onAbout = { game -> app.session.showGame(game.id) },
        )
        app.session.openMenu(MenuSpec(
            face = {
                val game = model.focused
                SheetFace(text(R.string.search), hue = BoxHues.Screen, fillsStage = true, poster = {
                    if (game == null) Nothing(model) else GameScene(game.id, game.title, nameOf(game))
                })
            },
            onClosed = back,
            custom = { modifier, finish -> Search(model, modifier, finish) },
            onInput = model::onPad,
            hints = { hintsOf(model) },
            showsTitle = false,
        ) { emptyList() })
        return PadResult.Opened
    }

    /** The platform, and which of several versions it is. */
    private fun nameOf(game: Game): String {
        val system = app.library.systems.firstOrNull { it.id == game.systemId }?.name.orEmpty()
        return app.library.versionWords(game.id, app.context)?.let { app.context.getString(R.string.home_two_facts, system, it) } ?: system
    }

    private fun hintsOf(model: SearchModel): List<Hint> {
        fun hint(button: PadButton, verb: Int, action: PadAction) = Hint(button, text(verb)) { app.focus.press(action) }
        return if (model.onGames) {
            listOf(
                hint(PadButton.A, R.string.systems_play, PadAction.Open), hint(PadButton.B, R.string.hint_back, PadAction.Back),
                hint(PadButton.Y, R.string.hint_options, PadAction.Options),
            )
        } else {
            listOf(
                hint(PadButton.X, R.string.key_delete, PadAction.Favourite), hint(PadButton.Y, R.string.search, PadAction.Options),
                hint(PadButton.A, R.string.hint_type, PadAction.Open), hint(PadButton.B, R.string.hint_close, PadAction.Back),
            )
        }
    }
}

@Composable
private fun Nothing(model: SearchModel) = Box(Modifier.fillMaxSize()) {
    ConsoleScene(BoxHues.Screen, null, R.drawable.ic_search)
    // The hands already say that nothing was found, so the stage repeats what was looked for.
    PosterWords(model.pad.text.ifBlank { stringResource(R.string.search_about) }, null)
}

@OptIn(ExperimentalCoroutinesApi::class)
@Composable
private fun Search(model: SearchModel, modifier: Modifier, finish: (PadResult) -> Unit) {
    val browser = LocalContext.current.loft.library.browser
    // Until something is typed, what was played last is the best guess.
    LaunchedEffect(browser, model) {
        val typed = snapshotFlow { model.pad.text }
        typed.map { it.isBlank() }.distinctUntilChanged()
            .flatMapLatest { blank ->
                if (blank) browser.recentlyPlayed(MOST).map { "" to it } else browser.searchWithQuery(typed, MOST)
            }
            .collect { (query, games) -> model.show(games.map(LibraryGame::toGame), query) }
    }
    val typed = model.pad.text
    val count = model.found.size
    val focused = model.focused
    BoxWithConstraints(modifier.fillMaxSize()) {
        // Reserve a visible results strip even when the keyboard must fit a single short panel.
        val keys = (maxHeight - Size.option * 2 - Space.x2 * 2).coerceAtLeast(0.dp)
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x2)) {
            TypedLine(
                typed, stringResource(R.string.search_hint), R.drawable.ic_search,
                aside = when {
                    model.pending -> null
                    model.onGames && focused != null -> focused.title
                    typed.isBlank() -> if (count > 0) stringResource(R.string.group_recent) else null
                    count >= MOST -> "$MOST+"
                    else -> pluralStringResource(R.plurals.search_found, count, count)
                },
            )
            Results(model, Modifier.weight(1f).fillMaxWidth(), finish)
            KeyPadView(model.pad, !model.onGames, { row, key -> finish(model.tapKey(row, key)) }, Modifier.heightIn(max = keys))
        }
    }
}

@Composable
private fun Results(model: SearchModel, modifier: Modifier, finish: (PadResult) -> Unit) = BoxWithConstraints(modifier, Alignment.Center) {
    val games = model.found
    if (games.isEmpty()) {
        if (!model.pending && model.pad.text.isNotBlank()) LoftText(stringResource(R.string.search_none), Loft.type.body, color = Loft.colors.textSecondary)
        return@BoxWithConstraints
    }
    val side = min(maxHeight - Space.x2, LargestResult)
    val list = rememberLazyListState()
    val reduced = Loft.reduceMotion
    LaunchedEffect(list, model.index, games) { list.show(model.index, reduced) }
    FocusArea(Modifier.fillMaxWidth(), model.onGames) {
        LazyRow(
            Modifier.fillMaxWidth(), list, PaddingValues(horizontal = Space.x1, vertical = Space.x1),
            horizontalArrangement = Arrangement.spacedBy(Size.gap),
        ) {
            itemsIndexed(games, key = { _, game -> game.id }) { at, game ->
                Result(game, at == model.index && model.onGames, side) { finish(model.tapGame(at, game.id)) }
            }
        }
    }
}

@Composable
private fun Result(game: Game, focused: Boolean, side: Dp, onTap: () -> Unit) {
    val look = LocalContext.current.loft.library.lookOf(game.systemId)
    val frame = Modifier.focusTarget(focused, Radius.md, scale = 1f).onTap { onTap() }
    if (side >= Size.feature) {
        Box(frame.size(side).piece(Radius.md)) {
            Well(Radius.md, Size.frame) { GameBlock(game.id, game.title, look, SquareArt, side - Size.frame * 2, Modifier.fillMaxSize()) }
        }
        return
    }
    // Too low for a name on the picture, so it stands beside it.
    Row(
        frame.size(side * LOW_SHAPE, side).piece(Radius.md).padding(Space.x1), Arrangement.spacedBy(Space.x2), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(side - Space.x2).clip(RoundedCornerShape(Radius.sm))) {
            GameBlock(game.id, game.title, look, SquareArt, side - Space.x2, Modifier.fillMaxSize())
        }
        LoftText(game.title, Loft.type.label, Modifier.weight(1f).padding(end = Space.x1), maxLines = 2)
    }
}

private suspend fun LazyListState.show(index: Int, reduced: Boolean) {
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return scrollToItem(index)
    val end = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
    val way = when {
        item.offset < 0 -> item.offset
        item.offset + item.size > end -> item.offset + item.size - end
        else -> return
    }.toFloat()
    if (reduced) scrollBy(way) else animateScrollBy(way, Motion.focus())
}

internal fun LibraryGame.toGame() = Game(id, systemId, title)

private const val MOST = 40
private const val LOW_SHAPE = 2.6f
private val LargestResult = Size.feature * 1.6f
