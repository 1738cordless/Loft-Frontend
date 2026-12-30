package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.min
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.lifted
import dev.cordless.loft.ui.screens.home.widgets.PictureStore
import dev.cordless.loft.ui.screens.home.widgets.PictureView
import dev.cordless.loft.ui.screens.home.widgets.rememberPicture
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Space

@Composable
internal fun WithCoverPictures(pictures: PictureStore, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalCoverPictures provides pictures, content = content)

/** A system at the size of an icon: its own picture, or its mark. */
@Composable
internal fun SystemThumb(dress: SystemDress, size: Dp) {
    val pictures = LocalCoverPictures.current
    if (dress.picture == null || pictures == null) return IconPlate(dress.mark.icon, dress.hue, size)
    val px = with(LocalDensity.current) { size.roundToPx() }
    val picture = rememberPicture(pictures, dress.picture, px, px, fill = true) { }
    PictureView(picture, playing = false, Modifier.size(size).lifted(Radius.sm).clip(RoundedCornerShape(Radius.sm)))
}

@Composable
internal fun GameThumb(hue: Color, aspect: Float, size: Dp) {
    val high = min(size, size / aspect)
    BlankGameCover(hue, DpSize(high * aspect, high))
}

@Composable
internal fun LargeGame(game: Game, system: SystemDef, hue: Color, isFavourite: Boolean) =
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
        val size = largest(maxWidth, maxHeight, system.coverAspect)
        Box(Modifier.lifted(coverRadius(size))) {
            GameCover(game.title, system.shortName, hue, size)
            if (isFavourite) FavouriteBadge()
        }
    }

private enum class Shows { Cover, Games, Shelf }

/** What the focused row of the platform page changes: the cover, its games, or the row of all systems. */
@Composable
internal fun PlatformPoster(rowId: String?, state: LibraryState, actions: LibraryActions) {
    val shows = when {
        rowId == null -> Shows.Cover
        rowId.startsWith(LibraryMenus.ALL) -> Shows.Shelf
        rowId in GameRows -> Shows.Games
        else -> Shows.Cover
    }
    val entry = state.system ?: return
    TakeTurns(shows to entry.system.id, Modifier.fillMaxSize(), Alignment.Center, grow = 0.95f) { (what, id) ->
        if (what == Shows.Cover) {
            val system = state.entry(id)?.system ?: return@TakeTurns
            BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
                val size = largest(maxWidth, maxHeight, SYSTEM_ASPECT)
                Box(Modifier.lifted(coverRadius(size))) { SystemCover(system, state.dressOf(system), size) }
            }
        } else {
            FocusArea(Modifier.fillMaxSize().fadeSides(), active = false) {
                val view = if (what == Shows.Shelf) state.shelfView else state.gamesView(id)
                if (view == LibraryView.Cross) {
                    CrossView(state, actions, active = false)
                } else {
                    val items = if (what == Shows.Shelf) systemItems(state, actions) { } else gameItems(id, state, actions) { }
                    val look = if (what == Shows.Shelf) state.prefs.shelf else state.prefs.of(id).look
                    ShelfView(items, view == LibraryView.Grid, look, actions.places, active = false)
                }
            }
        }
    }
}

/** The row runs on to both sides, so its ends dissolve instead of being cut. */
private fun Modifier.fadeSides(): Modifier = clipToBounds()
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val share = Space.x12.toPx() / size.width
        val mask = Brush.horizontalGradient(0f to Color.Transparent, share to Color.Black, 1 - share to Color.Black, 1f to Color.Transparent)
        drawRect(mask, blendMode = BlendMode.DstIn)
    }

private val GameRows = setOf("view", "size", "gap", "titles", "sort")

private fun largest(width: Dp, height: Dp, aspect: Float): DpSize {
    val high = min(height * 0.94f, width * 0.5f / aspect)
    return DpSize(high * aspect, high)
}
