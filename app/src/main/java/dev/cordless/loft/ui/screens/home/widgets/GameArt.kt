package dev.cordless.loft.ui.screens.home.widgets

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.LibraryHub
import dev.cordless.loft.data.browse.groupHue
import dev.cordless.loft.data.browse.isGroup
import dev.cordless.loft.data.catalog.SystemMark
import dev.cordless.loft.data.scrape.MediaKey
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.loft
import dev.cordless.loft.ui.components.Bundled
import dev.cordless.loft.ui.components.Console
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RaisedMark
import dev.cordless.loft.ui.components.SmallConsole
import dev.cordless.loft.ui.components.consoleOf
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.systems.hueAt
import dev.cordless.loft.ui.screens.systems.icon
import dev.cordless.loft.ui.theme.InLight
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.lightFor
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Pictures that are square or nearly so, and pictures that are wide, best first. */
internal val SquareArt = listOf(MediaKind.Icon, MediaKind.Cover, MediaKind.TitleScreen)
internal val TallArt = listOf(MediaKind.Cover, MediaKind.Icon, MediaKind.TitleScreen)
internal val WideArt = listOf(MediaKind.Hero, MediaKind.TitleScreen, MediaKind.Screenshot, MediaKind.Cover)

/** The colour and the mark of the platform a game belongs to, for when it has no art of its own. */
@Immutable
internal data class GameLook(val hue: Color, @param:DrawableRes val icon: Int, val console: Console? = null)

internal fun LibraryHub.lookOf(systemId: String): GameLook {
    val own = looks.value.of(systemId)
    val shelf = if (isGroup(systemId)) groups.value.firstOrNull { it.system.id == systemId }?.system else systems.firstOrNull { it.id == systemId }
    val place = if (isGroup(systemId)) groupHue(systemId) else placeOf(systemId)
    return GameLook(hueAt(own.hue ?: place ?: 0), (own.mark ?: shelf?.mark ?: SystemMark.Controller).icon, consoleOf(systemId))
}

/** The first of [kinds] that is on the device for this game. Null when there is none. */
@Composable
internal fun artOf(id: String, kinds: List<MediaKind>): MediaKind? {
    val volume by LocalContext.current.loft.library.artwork.volume.collectAsState()
    val cache = volume?.cache ?: return null
    return key(cache, id, kinds) {
        val found = remember { cache.state.map { all -> kinds.firstOrNull { MediaKey(id, it) in all } }.distinctUntilChanged() }
        found.collectAsState(kinds.firstOrNull { cache.find(id, it) != null }).value
    }
}

/** Everything about a game that has a marquee and no background, in the light its marquee needs. */
@Composable
internal fun InLightOf(id: String, content: @Composable () -> Unit) {
    val volume by LocalContext.current.loft.library.artwork.volume.collectAsState()
    val cache = volume?.cache
    val all = cache?.state?.collectAsState()?.value.orEmpty()
    val logo = all[MediaKey(id, MediaKind.Logo)]?.takeIf { MediaKey(id, MediaKind.Hero) !in all }
    InLight(lightFor(logo?.brightness), content)
}

/** A game as a block: its art from edge to edge, or paper with its name when there is none. */
@Composable
internal fun GameBlock(id: String, title: String, look: GameLook, kinds: List<MediaKind>, size: Dp, modifier: Modifier = Modifier) {
    LibraryPicture(id, kinds, modifier, ContentScale.Crop) { GamePaper(title, look, size) }
}

/** [size] is the shorter side. Below a certain size there is only room for the mark. */
@Composable
internal fun GamePaper(title: String, look: GameLook, size: Dp, titled: Boolean = true) {
    val hasWords = titled && size >= WordsFrom
    val paper: @Composable BoxScope.() -> Unit = {
        val align = if (hasWords) Alignment.BottomEnd else Alignment.Center
        // On a small one the name needs the room; on a large one the picture may fill what is left of it.
        val side = size * if (!hasWords) 0.86f else if (size < LargeFrom) 0.48f else 0.6f
        if (look.console != null) SmallConsole(look.console, Modifier.align(align).size(side))
        else RaisedMark(look.icon, side * 0.6f, Modifier.align(align).size(side))
        if (hasWords) LoftText(
            title, if (size < LargeFrom) Loft.type.label else Loft.type.headline,
            Modifier.align(Alignment.TopStart).padding(if (size < LargeFrom) Space.x2 else Space.x3), maxLines = 2,
        )
    }
    CoverBlock(title, look.hue, paper)
}

private val WordsFrom = 72.dp
private val LargeFrom = 136.dp
