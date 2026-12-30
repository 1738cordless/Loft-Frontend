package dev.cordless.loft.ui.screens.home.widgets

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.theme.Space

/** Every widget is always in one of these, and has a designed look for each. */
sealed interface WidgetState {
    data object Loading : WidgetState
    data class Empty(val invitation: UiText) : WidgetState
    data object Ready : WidgetState
    data class Error(val problem: UiText) : WidgetState
}

/** The room a tile gives its content, before padding. */
@Immutable
data class TileBox(val size: TileSize, val width: Dp, val height: Dp, val isCompact: Boolean) {
    val padding: Dp = when {
        size == TileSize.Large -> Space.x4
        isCompact -> Space.x2
        else -> Space.x3
    }
    val innerHeight get() = height - padding * 2
}

/** One contract for everything that can stand on a shelf, so the shelf treats them all the same. */
interface LoftWidget {
    /** Saved in the layout, so it never changes. */
    val id: String

    @get:StringRes val title: Int
    @get:StringRes val about: Int
    @get:DrawableRes val icon: Int

    /** Smallest first: every widget is designed for all four. */
    val sizes: List<TileSize> get() = TileSize.entries
    val firstSize: TileSize

    /** The widget's mood, washed faintly over the backdrop while it is focused. */
    val hue: Color

    fun state(tile: Tile): WidgetState
    fun name(tile: Tile): UiText = text(title)
    fun tint(tile: Tile): Color? = hue

    /** The colour of the tile itself. Only the smallest are coloured all over, because they hold no words. */
    fun face(tile: Tile): Color? = if (tile.size == TileSize.Small) hue else null

    /** The verb for A, or null when the widget only has options. */
    fun verb(tile: Tile): UiText?

    /** One line under the verb in the menu. A widget that is not ready has nothing true to say. */
    fun verbAbout(tile: Tile): UiText? = text(about).takeIf { state(tile) == WidgetState.Ready }
    fun open(tile: Tile): PadResult

    /** Rows of its own in the tile's menu, between moving and removing. */
    fun options(tile: Tile): List<RowItem> = emptyList()

    /** What it looks like at the size of an icon, beside its name. */
    @Composable
    fun Art(tile: Tile, size: Dp) = IconPlate(icon, tint(tile) ?: hue, size)

    /** [live] is true while the widget may animate. */
    @Composable
    fun Content(tile: Tile, box: TileBox, live: Boolean)

    /** What the stage shows while the tile is focused. */
    @Composable
    fun Poster(tile: Tile, live: Boolean)
}
