package dev.cordless.loft.ui.screens.systems

import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.min
import dev.cordless.loft.R
import dev.cordless.loft.data.catalog.SystemEntry
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.delay

/** How strongly a pattern prints on the stage: enough to see, never enough to fight the words. */
internal const val STAGE_PRINT = 0.22f

/** What the poster is about. [index] and [count] travel with it, so a fading poster stays true. */
private data class Subject(val systemId: String, val gameId: String?, val index: Int, val count: Int)

@Composable
internal fun SystemsStage(state: LibraryState, modifier: Modifier) {
    if (state.loading != Loading.Ready) {
        Box(modifier)
        return
    }
    val subject = rested(subjectOf(state) ?: return Box(modifier))
    val fade: FiniteAnimationSpec<Float> = tween(if (Loft.reduceMotion) Motion.FAST else Motion.SLOW, easing = Motion.Standard)
    Box(modifier) {
        Crossfade(state.lookIndexOf(subject.systemId), Modifier.fillMaxSize(), fade, "stage pattern") { StagePattern(it) }
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(LocalStageInsets.current)
                .padding(horizontal = Size.marginStage, vertical = if (LocalSingleScreen.current) Space.x1 else Space.x2),
        ) {
            val width = maxWidth
            val height = maxHeight
            Crossfade(subject, Modifier.fillMaxSize(), fade, "poster") { Poster(it, state, width, height) }
        }
    }
}

private fun subjectOf(state: LibraryState): Subject? {
    val systemId = state.system?.system?.id ?: return null
    if (state.level == Level.Systems) return Subject(systemId, null, state.systemIndex, state.systems.size)
    val games = state.games(systemId)
    val index = state.gameIndex(systemId)
    return Subject(systemId, games.getOrNull(index)?.id, index, games.size)
}

@Composable
private fun StagePattern(lookIndex: Int) {
    val colors = Loft.colors
    val inks = remember(lookIndex, colors) { inksFor(hueAt(lookIndex), colors) }
    val motif = Motif.at(lookIndex)
    // Faded as one picture: fading each shape would show every place where two of them overlap.
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = STAGE_PRINT }.drawBehind { motif.draw(this, inks.hue, inks.soft) })
}

@Composable
private fun Poster(subject: Subject, state: LibraryState, width: Dp, height: Dp) {
    val entry = state.entry(subject.systemId) ?: return
    val game = subject.gameId?.let { id -> entry.games.firstOrNull { it.id == id } }
    Row(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x6), Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            if (subject.count > 0) {
                LoftText(
                    stringResource(R.string.systems_position, subject.index + 1, subject.count),
                    Loft.type.label, color = Loft.colors.textSecondary,
                )
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.x3), verticalAlignment = Alignment.CenterVertically) {
                LoftText(game?.title ?: entry.system.name, Loft.type.display, Modifier.weight(1f, fill = false))
                if (entry.isSample) SampleChip()
            }
            LoftText(facts(entry, isGame = game != null, state), Loft.type.body, color = Loft.colors.textSecondary)
            // On one shared screen the note is the first thing to give up its line.
            if (entry.isSample && height >= notesNeed()) {
                LoftText(
                    stringResource(R.string.systems_sample_note), Loft.type.label,
                    Modifier.padding(top = Space.x1), Loft.colors.textSecondary,
                )
            }
        }
        if (game != null) {
            val size = posterCover(width, height, entry.system.coverAspect)
            Box(Modifier.align(Alignment.CenterVertically)) {
                GameCover(game.title, entry.system.shortName, hueAt(state.lookIndexOf(entry.system.id)), size)
                if (state.isFavourite(game)) FavouriteBadge()
            }
        }
    }
}

/** The height all four lines of the poster take together. */
@Composable
private fun notesNeed(): Dp {
    val type = Loft.type
    return with(LocalDensity.current) {
        listOf(type.label, type.display, type.body, type.label).fold(Space.x2) { sum, style -> sum + style.lineHeight.toDp() }
    }
}

internal fun posterCover(width: Dp, height: Dp, aspect: Float): DpSize {
    val tall = min(height * 0.82f, width * 0.36f / aspect)
    return DpSize(tall * aspect, tall)
}

@Composable
private fun facts(entry: SystemEntry, isGame: Boolean, state: LibraryState): String {
    if (isGame) {
        return stringResource(R.string.systems_facts, entry.system.name, stringResource(R.string.systems_not_played))
    }
    val games = pluralStringResource(R.plurals.systems_games, entry.games.size, entry.games.size)
    if (LocalSingleScreen.current) return games
    val playOn = state.prefs.of(entry.system.id).playOn ?: entry.system.playOn
    return stringResource(R.string.systems_facts, games, stringResource(playOn.fact))
}

@Composable
private fun SampleChip() = Box(
    Modifier.background(Loft.colors.surface, Shapes.sm).padding(horizontal = Space.x2, vertical = Space.x1),
) { LoftText(stringResource(R.string.systems_sample), Loft.type.label, color = Loft.colors.textSecondary) }

/**
 * Follows [value] at once after a single move, but while moves come quickly it waits until they
 * rest, so the stage never flashes through everything a held direction passes.
 */
@Composable
private fun <T> rested(value: T): T {
    var shown by remember { mutableStateOf(value) }
    val lastMove = remember { longArrayOf(0) }
    LaunchedEffect(value) {
        val now = SystemClock.uptimeMillis()
        val isFast = now - lastMove[0] < Motion.REST
        lastMove[0] = now
        if (isFast) delay(Motion.REST)
        shown = value
    }
    return shown
}
