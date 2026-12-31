package dev.cordless.loft.ui.screens.systems

import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.play.GamePlay
import dev.cordless.loft.loft
import dev.cordless.loft.ui.components.BoxBlock
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.Lift
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RaisedMark
import dev.cordless.loft.ui.components.Well
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.tileFrame
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A large box on a game's page. [verb] is what the hint on the stage says about it. */
internal class DetailAction(
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    @param:StringRes val verb: Int,
    val onOpen: () -> PadResult,
)

/** The boxes stand in one row, so only left and right move between them. */
internal class DetailActions(val items: List<DetailAction>) {
    var index by mutableIntStateOf(0)
        private set
    val focused get() = items[index]

    fun move(action: PadAction): Boolean {
        val next = when (action) {
            PadAction.Left -> index - 1
            PadAction.Right -> index + 1
            else -> return false
        }
        if (next !in items.indices) return false
        index = next
        return true
    }

    fun tap(at: Int): PadResult {
        index = at
        return items[at].onOpen()
    }

    /** Every game starts at Play. */
    fun reset() {
        index = 0
    }
}

/** One game: its box, what Loft knows about it, and what can be done with it. */
@Composable
internal fun GameDetailHands(state: LibraryState, actions: DetailActions, active: Boolean, onResult: (PadResult) -> Unit) {
    val game = state.game ?: return
    val entry = state.entry(game.systemId) ?: return
    LaunchedEffect(game.id) { actions.reset() }
    val hue = state.hueOf(entry.system.id)
    val art = rememberArt(game.id, GameArt).firstOrNull()?.aspect
    val history by LocalContext.current.loft.library.plays.history.collectAsState()
    val facts = factsOf(entry.system, history.of(game.id))
    val isFavourite = state.isFavourite(game)
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = Size.marginHands + Space.x1, vertical = Space.x4)) {
        val isWide = maxWidth > maxHeight * 2.4f
        val cover = detailCover(maxWidth, if (isWide) maxHeight else maxHeight - ActionHeight - Space.x4, art ?: entry.system.coverAspect)
        val box: @Composable () -> Unit = {
            val frame = tileFrame(minOf(cover.width, cover.height))
            Box(Modifier.size(cover).piece(coverRadius(cover))) { Well(coverRadius(cover), frame) {
                GameCover(game, entry.system.shortName, hue, DpSize(cover.width - frame * 2, cover.height - frame * 2), mark = state.dressOf(entry.system).mark)
                if (isFavourite) FavouriteBadge()
            } }
        }
        val boxes: @Composable (Modifier) -> Unit = { modifier ->
            FocusArea(modifier, active) { ActionBoxes(actions, isFavourite, onResult) }
        }
        if (isWide) {
            Row(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x6), Alignment.CenterVertically) {
                box()
                Column(Modifier.weight(1f), Arrangement.spacedBy(Space.x3)) {
                    LoftText(game.title, Loft.type.title)
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.x2)) { facts.forEach { Fact(it) } }
                    boxes(Modifier.fillMaxWidth().height(LowActionHeight))
                }
            }
        } else {
            Column(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x4, Alignment.CenterVertically)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.x4), verticalAlignment = Alignment.CenterVertically) {
                    box()
                    Column(Modifier.weight(1f), Arrangement.spacedBy(Space.x2)) {
                        LoftText(game.title, Loft.type.title, Modifier.padding(bottom = Space.x1), maxLines = 2)
                        facts.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.x2)) { pair.forEach { Fact(it) } }
                        }
                    }
                }
                boxes(Modifier.fillMaxWidth().height(ActionHeight))
            }
        }
    }
}

private val ActionHeight = 96.dp
private val LowActionHeight = 68.dp

/** [short] says the same when there is no room for [value]. */
private class FactBox(val label: String, val value: String, val short: String = value)

/** Only what is known. A game that was never played says so once instead of showing three zeros. */
@Composable
private fun factsOf(system: SystemDef, play: GamePlay): List<FactBox> = buildList {
    add(FactBox(stringResource(R.string.platforms_fact_platform), system.name, system.shortName))
    val label = stringResource(R.string.platforms_fact_last)
    if (play.times == 0) {
        add(FactBox(label, stringResource(R.string.platforms_fact_never)))
        return@buildList
    }
    add(FactBox(label, dayWords(play.lastPlayedBy(System.currentTimeMillis()))))
    if (play.played > 0) add(FactBox(stringResource(R.string.platforms_fact_time), timeWords(play.played)))
    add(FactBox(stringResource(R.string.platforms_fact_times), play.times.toString()))
}

@Composable
private fun dayWords(at: Long): String {
    val zone = ZoneId.systemDefault()
    return when (daysBetween(at, LocalDate.now(zone), zone)) {
        0L -> stringResource(R.string.platforms_fact_today)
        1L -> stringResource(R.string.platforms_fact_yesterday)
        else -> DateUtils.formatDateTime(LocalContext.current, at, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
    }
}

/** Nights between [at] and [today], so something from late last night is yesterday. */
internal fun daysBetween(at: Long, today: LocalDate, zone: ZoneId): Long =
    today.toEpochDay() - Instant.ofEpochMilli(at).atZone(zone).toLocalDate().toEpochDay()

@Composable
private fun timeWords(millis: Long): String {
    val minutes = millis / DateUtils.MINUTE_IN_MILLIS
    return when {
        minutes < 1 -> stringResource(R.string.shelf_under_minute)
        minutes < 60 -> stringResource(R.string.shelf_minutes, minutes)
        minutes % 60 == 0L -> stringResource(R.string.shelf_hours, minutes / 60)
        else -> stringResource(R.string.shelf_duration, minutes / 60, minutes % 60)
    }
}

@Composable
private fun RowScope.Fact(fact: FactBox) {
    val colors = Loft.colors
    Column(
        Modifier.weight(1f).piece(Radius.sm, Lift.Low)
            .padding(horizontal = Space.x3, vertical = Space.x2),
    ) {
        LoftText(fact.label, Loft.type.label, color = colors.textMuted)
        BoxWithConstraints {
            val measurer = rememberTextMeasurer(cacheSize = 0)
            val style = Loft.type.body
            val room = constraints.maxWidth
            val value = remember(fact.value, style, room) {
                if (measurer.measure(fact.value, style, maxLines = 1, softWrap = false).size.width <= room) fact.value else fact.short
            }
            LoftText(value, style)
        }
    }
}

@Composable
private fun ActionBoxes(actions: DetailActions, isFavourite: Boolean, onResult: (PadResult) -> Unit) {
    val colors = Loft.colors
    Row(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x4)) {
        actions.items.forEachIndexed { index, action ->
            val isPlay = index == 0
            val isStar = action.icon == R.drawable.ic_star
            val hue = if (isPlay) colors.accent else if (isStar) SystemHues[4] else SystemHues[3]
            BoxBlock(
                index == actions.index, hue, { onResult(actions.tap(index)) },
                Modifier.weight(if (isPlay) 1.5f else 1f).fillMaxHeight()
                    .then(if (isStar) Modifier.semantics { toggleableState = ToggleableState(isFavourite) } else Modifier),
                solid = isPlay,
            ) {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = Space.x1),
                    Arrangement.spacedBy(Space.x1, Alignment.CenterVertically), Alignment.CenterHorizontally,
                ) {
                    if (isPlay) RaisedMark(action.icon, Space.x8)
                    else IconPlate(action.icon, if (isStar && !isFavourite) SystemHues.last() else hue, Space.x8)
                    LoftText(stringResource(action.label), Loft.type.label)
                }
            }
        }
    }
}

/** As large as the height allows while the words beside it keep more than half the width. */
internal fun detailCover(width: Dp, height: Dp, aspect: Float): DpSize {
    val tall = min(height, width * 0.4f / aspect)
    return DpSize(tall * aspect, tall)
}
