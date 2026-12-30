package dev.cordless.loft.ui.screens.systems

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.min
import dev.cordless.loft.R
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.data.catalog.SystemEntry
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.data.scrape.platformArtId
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.lifted
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.delay

/** What the poster is about. [index] and [count] travel with it, so a fading poster stays true. */
private data class Subject(val systemId: String, val gameId: String?, val index: Int, val count: Int)

@Composable
internal fun SystemsStage(state: LibraryState, launchScreen: LaunchPreference, modifier: Modifier) {
    if (state.loading != Loading.Ready) {
        Box(modifier)
        return
    }
    val subject = rested(subjectOf(state) ?: return Box(modifier))
    Box(modifier) {
        if (subject.look(state).background) {
            LibraryPicture(
                subject.artId, listOf(MediaKind.Hero),
                Modifier.fillMaxSize().graphicsLayer { alpha = 0.22f }, ContentScale.Crop,
            )
        }
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(LocalStageInsets.current)
                .padding(horizontal = Size.marginStage, vertical = if (LocalSingleScreen.current) Space.x1 else Space.x2),
        ) {
            val width = maxWidth
            val height = maxHeight
            TakeTurns(subject, Modifier.fillMaxSize(), grow = 0.95f) { Poster(it, state, launchScreen, width, height) }
        }
    }
}

private val Subject.artId: String get() = gameId ?: platformArtId(systemId)

private fun Subject.look(state: LibraryState): ShelfLook =
    if (gameId == null) state.prefs.shelf else state.prefs.of(systemId).look

private fun subjectOf(state: LibraryState): Subject? {
    val systemId = state.system?.system?.id ?: return null
    if (state.level == Level.Systems) return Subject(systemId, null, state.systemIndex, state.systems.size)
    val games = state.games(systemId)
    val index = state.gameIndex(systemId)
    return Subject(systemId, games.getOrNull(index)?.id, index, games.size)
}

@Composable
private fun Poster(subject: Subject, state: LibraryState, launchScreen: LaunchPreference, width: Dp, height: Dp) {
    val entry = state.entry(subject.systemId) ?: return
    val game = subject.gameId?.let { id -> entry.games.firstOrNull { it.id == id } }
    Row(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x6), Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.x2), verticalAlignment = Alignment.CenterVertically) {
                if (subject.count > 0) {
                    LoftText(
                        stringResource(R.string.systems_position, subject.index + 1, subject.count),
                        Loft.type.label, color = Loft.colors.textSecondary,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            val title: @Composable () -> Unit = {
                LoftText(
                    game?.title ?: entry.system.name, Loft.type.display, Modifier.fillMaxWidth(),
                    maxLines = if (height >= notesNeed() * 1.5f) 2 else 1,
                )
            }
            if (subject.look(state).marquee) {
                LibraryPicture(
                    subject.artId, listOf(MediaKind.Logo), Modifier.fillMaxWidth().heightIn(max = height * 0.45f),
                    fallback = title,
                )
            } else title()
            LoftText(facts(entry, isGame = game != null, state, launchScreen), Loft.type.body, color = Loft.colors.textSecondary)
        }
        val size = posterCover(width, height, if (game == null) SYSTEM_ASPECT else entry.system.coverAspect)
        Box(Modifier.align(Alignment.CenterVertically).lifted(coverRadius(size))) {
            if (game == null) {
                SystemCover(entry.system, state.dressOf(entry.system), size)
            } else {
                GameCover(game, entry.system.shortName, state.hueOf(entry.system.id), size)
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
private fun facts(entry: SystemEntry, isGame: Boolean, state: LibraryState, launchScreen: LaunchPreference): String {
    if (isGame) {
        return entry.system.name
    }
    val games = pluralStringResource(R.plurals.systems_games, entry.games.size, entry.games.size)
    if (LocalSingleScreen.current) return games
    val playOn = effectivePlatformScreen(state.prefs.of(entry.system.id).playOn, entry.system.playOn, launchScreen)
    return stringResource(R.string.systems_facts, games, stringResource(playOn.fact))
}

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
