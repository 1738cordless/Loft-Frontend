package dev.cordless.loft.ui.screens.surprise

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import dev.cordless.loft.AppContainer
import dev.cordless.loft.LibraryHub
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.browse.surprise
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.OptionMark
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.counted
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.widgets.SquareArt
import dev.cordless.loft.ui.screens.home.widgets.lookOf
import dev.cordless.loft.ui.screens.systems.BoxArt
import dev.cordless.loft.ui.screens.systems.GameScene
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion

/** Where a surprise may come from. */
internal class SurpriseShelf(val name: UiText, val icon: Int, val games: () -> List<String>)

/** Picks a game nobody asked for, and shows it with one button to play it and one for another. */
internal class SurprisePage(private val app: AppContainer) {
    private val library get() = app.library

    /** [reel] is what flies past before the picked game, which is its last. [turn] tells two picks of the same game apart. */
    private class Pick(val turn: Int, val reel: List<LibraryGame>) {
        val game get() = reel.last()
    }

    private var pick by mutableStateOf<Pick?>(null)
    private var from by mutableStateOf(0)
    private var shelves by mutableStateOf(emptyList<SurpriseShelf>())
    private var shown = emptyList<String>()

    /** [here] is the shelf the player stands at, which is then the first place to look. */
    fun open(here: SurpriseShelf? = null, back: () -> Unit = {}): PadResult {
        shelves = listOfNotNull(here) + everything() + listOf(favourites(), unplayed()).filter { it.games().isNotEmpty() }
        from = 0
        pick = null
        another()
        lateinit var page: MenuSpec
        page = MenuSpec(
            face = {
                SheetFace(text(R.string.surprise), hue = BoxHues.Play, fillsStage = true, poster = {
                    TakeTurns(pick, Modifier.fillMaxSize(), Alignment.Center, contentKey = { it?.turn }) { now ->
                        if (now != null) GameScene(now.game.id, now.game.title, library.systems.firstOrNull { it.id == now.game.systemId }?.name.orEmpty())
                    }
                })
            },
            onClosed = back,
        ) { rows(page) }
        app.session.openMenu(page)
        return PadResult.Opened
    }

    private fun everything() = SurpriseShelf(text(R.string.surprise_all), R.drawable.ic_grid) { games { true } }
    private fun favourites() = SurpriseShelf(text(R.string.group_favourites), R.drawable.ic_star) { library.marks.state.value.favourites.let { loved -> games { it in loved } } }
    private fun unplayed() = SurpriseShelf(text(R.string.more_show_unplayed), R.drawable.ic_disc) { library.plays.history.value.let { plays -> games { plays.of(it).times == 0 } } }

    /** Of all games that are on show. A platform that only holds other apps has no games in it. */
    private fun games(isWanted: (String) -> Boolean): List<String> {
        val hidden = library.marks.state.value.hidden
        val apps = library.systems.filter { it.appFiles && it.installedApps == null }.map { it.id }.toSet()
        return library.index.value?.games.orEmpty().filter { it.systemId !in apps && it.id !in hidden && isWanted(it.id) }.map { it.id }
    }

    private fun another(): PadResult {
        val index = library.index.value ?: return PadResult.Edge
        val pool = shelves.getOrNull(from)?.games?.invoke().orEmpty()
        val next = surprise(pool, library.plays.history.value, shown, System.currentTimeMillis())?.let(index::game)
        if (next == null) {
            pick = null
            return PadResult.Edge
        }
        if (pool.all { it in shown }) shown = emptyList()
        shown = (shown + next.id).takeLast(REMEMBERED)
        val passing = List(PASSING) { pool.random() }.mapNotNull(index::game)
        pick = Pick((pick?.turn ?: 0) + 1, listOfNotNull(pick?.game) + passing + next)
        return PadResult.Selected
    }

    private fun rows(page: MenuSpec): List<RowItem> = buildList {
        val now = pick
        if (now != null) {
            add(RowItem.Action(
                "play", text(R.string.systems_play), icon = R.drawable.ic_play, isFeature = true, hue = BoxHues.Play,
                art = { Reel(now.turn, now.reel, library) },
            ) {
                app.session.dismissPages()
                app.session.playGame(now.game.id)
            })
            add(RowItem.Action("another", text(R.string.surprise_another), text(R.string.surprise_another_about), R.drawable.ic_dice, hue = BoxHues.Look, span = BoxSpan.Wide) { another() })
        }
        add(RowItem.Choice(
            "from", text(R.string.surprise_from), shelves.getOrNull(from)?.let { counted(R.plurals.systems_games, it.games().size) }, R.drawable.ic_shelf,
            options = shelves.map { it.name }, marks = shelves.map { OptionMark.Icon(it.icon) }, selected = from, hue = BoxHues.Files, span = BoxSpan.Wide,
        ) { index ->
            from = index
            shown = emptyList()
            another()
        })
        if (now == null) return@buildList
        add(RowItem.Toggle(
            "favourite", text(R.string.systems_favourite), text(R.string.systems_favourite_about), R.drawable.ic_star,
            isOn = now.game.id in library.marks.state.value.favourites, hue = BoxHues.Love,
        ) { on -> library.marks.update { it.withFavourite(now.game.id, on) }; page.list.focusOn("favourite") })
        add(RowItem.Action("about", text(R.string.menu_about_game), text(R.string.systems_about_game_about), R.drawable.ic_info, hue = BoxHues.Facts) {
            app.session.dismissPages()
            app.session.showGame(now.game.id)
        })
    }

    private companion object {
        const val PASSING = 5

        /** Enough that nobody sees a game again soon, without keeping a list of a whole library. */
        const val REMEMBERED = 200
    }
}

/** Covers fly past and slow down until the picked one stands still. With Reduce motion it is simply there. */
@Composable
private fun Reel(turn: Int, games: List<LibraryGame>, library: LibraryHub) = key(turn) {
    val reduced = Loft.reduceMotion
    val last = games.lastIndex
    val at = remember { Animatable(if (reduced) last.toFloat() else 0f) }
    LaunchedEffect(Unit) { if (at.value < last) at.animateTo(last.toFloat(), tween(Motion.REVEAL + Motion.BACK, easing = Motion.Decelerate)) }
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val high = maxHeight
        val wide = maxWidth
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = -at.value * size.height }) {
            games.forEachIndexed { place, game ->
                // Once it stands still, only the picked one is left to draw.
                if (reduced && place != last) return@forEachIndexed
                Box(Modifier.offset(y = high * place).size(wide, high)) { BoxArt(game.id, library.lookOf(game.systemId).icon, SquareArt) }
            }
        }
    }
}
