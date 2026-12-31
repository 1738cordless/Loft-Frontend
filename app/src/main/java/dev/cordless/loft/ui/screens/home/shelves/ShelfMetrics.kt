package dev.cordless.loft.ui.screens.home.shelves

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size as Sizes
import dev.cordless.loft.ui.theme.Space
import kotlin.math.floor

/**
 * Every measurement of the shelves for one screen, in dp. Cells are square and as large as they can
 * be while four columns and a peek of the fifth fit across, and one tall shelf fits top to bottom.
 */
@Immutable
data class ShelfMetrics(val width: Float, val height: Float) {
    /** On a shared single screen the hands are about 208 dp tall, so everything but the tiles tightens. */
    val isCompact = height < COMPACT_BELOW

    val margin = Sizes.marginHands.value
    val gap = Sizes.gap.value
    val top = if (isCompact) Space.x1.value else Space.x3.value

    /** Space above the tiles (to the shelf's name) and below them (to its edge). The outline lives here. */
    val air = if (isCompact) Space.x2.value else Space.x2.value + 2f
    val between = if (isCompact) Space.x2.value else Space.x2.value + 2f
    val titleHeight = TITLE_LINE
    val edge = Sizes.lip.value

    val cell: Float = run {
        val across = (width - margin - gap * COLUMNS - PEEK) / COLUMNS
        val down = (height - top * 2 - titleHeight - air * 2 - edge - gap) / MAX_ROWS
        floor(minOf(across, down)).coerceIn(SMALLEST_CELL, LARGEST_CELL)
    }
    val step = cell + gap

    /** Boxes with round corners, not pills: a corner is never more than about a fifth of a small tile. */
    val corner = cell * CORNER

    /** How many columns the screen shows, the last one usually in part. */
    val columnsInView = (width - margin * 2 + gap) / step

    fun size(size: TileSize) = Size(size.cols * step - gap, size.rows * step - gap)
    fun shelfHeight(rows: Int) = titleHeight + air + rows * step - gap + air + edge
    fun shelfTop(shelves: List<PackedShelf>, index: Int): Float =
        shelves.take(index).fold(top) { y, shelf -> y + shelfHeight(shelf.rows) + between }

    fun contentHeight(shelves: List<PackedShelf>): Float =
        if (shelves.isEmpty()) 0f else shelfTop(shelves, shelves.size) - between + top

    /** Where a tile stands before any scrolling. */
    fun place(slot: Slot, shelfTop: Float) = Rect(
        Offset(margin + slot.col * step, shelfTop + titleHeight + air + slot.row * step), size(slot.size),
    )

    /** Big tiles grow by less, so the outline never reaches the shelf's name, its edge or a neighbour. */
    fun focusScale(size: TileSize): Float {
        val room = (air - Sizes.focusReach.value - Space.x1.value).coerceAtLeast(0f)
        val longest = size(size).maxDimension
        return minOf(Motion.FOCUS_SCALE, 1 + room * 2 / longest)
    }

    private companion object {
        const val COLUMNS = 4
        const val CORNER = 0.21f
        const val PEEK = 24f
        const val COMPACT_BELOW = 260f
        const val SMALLEST_CELL = 56f
        const val LARGEST_CELL = 132f

        /** The line height of `type.label`. */
        const val TITLE_LINE = 18f
    }
}
