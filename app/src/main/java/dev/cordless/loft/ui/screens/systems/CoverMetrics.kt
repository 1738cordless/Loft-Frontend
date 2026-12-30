package dev.cordless.loft.ui.screens.systems

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlin.math.roundToInt

/** Loft's own system covers all share one book-like shape. */
internal const val SYSTEM_ASPECT = 0.74f

/** The smallest cover that still holds readable words. */
private val SmallestCover = 96.dp
private val SmallestGridCover = 88.dp

/** How far the focus outline reaches past a cover, and a little air. */
internal val OutlineRoom = Size.focusGap + Size.focusStroke
private val EdgeRoom = OutlineRoom + Space.x1

/** Even the closest leaves room for a focused cover to grow without its outline touching a neighbour. */
internal val CoverGap.dp: Dp
    get() = when (this) {
        CoverGap.Close -> Size.gap
        CoverGap.Normal -> Space.x4
        CoverGap.Wide -> Space.x6
    }

internal data class CarouselMetrics(val coverHeight: Dp, val top: Dp, val anchor: Dp, val titleTop: Dp)

/**
 * The largest cover fits the height with its outline and title, and never takes more than half the
 * width, so the next cover is always in sight. [widest] is the widest cover shape in the row.
 */
internal fun carouselMetrics(
    width: Dp,
    height: Dp,
    widest: Float,
    look: ShelfLook,
    titleLine: Dp,
    /** The size to draw right now, which may still be on its way to the chosen one. */
    fraction: Float = look.sizeFraction,
): CarouselMetrics {
    val titleRoom = if (look.titles) titleLine + Space.x1 else 0.dp
    val byHeight = (height - titleRoom - EdgeRoom * 2) / Motion.FOCUS_SCALE
    val largest = min(byHeight, width / 2 / widest)
    val smallest = (largest * 0.6f).coerceAtLeast(SmallestCover).coerceAtMost(largest)
    val cover = lerp(smallest, largest, fraction)
    return CarouselMetrics(
        coverHeight = cover,
        top = (height - titleRoom - cover) / 2,
        anchor = anchorFor(width, cover * widest),
        titleTop = cover * grownHalf() + OutlineRoom + Space.x1,
    )
}

/** One third from the left, or a little further when a wide cover would touch the edge. */
private fun anchorFor(width: Dp, widestCover: Dp): Dp =
    max(width / 3, Size.marginHands + OutlineRoom + widestCover * Motion.FOCUS_SCALE / 2)

/** The bottom edge of a focused cover, as a share of its resting height. */
private fun grownHalf() = 1 + (Motion.FOCUS_SCALE - 1) / 2

/** Far enough under a cover that a focused one, with its outline, never touches the title. */
internal val GridTitleTop = OutlineRoom + Space.x2

internal data class GridMetrics(val columns: Int, val coverWidth: Dp, val coverHeight: Dp, val under: Dp)

/** Picks the number of columns whose covers come closest to the wanted size, then fills the width. */
internal fun gridMetrics(width: Dp, height: Dp, aspect: Float, look: ShelfLook, titleLine: Dp): GridMetrics {
    val gap = look.gap.dp
    val room = width - Size.marginHands * 2
    val under = if (look.titles) GridTitleTop + titleLine else 0.dp
    val largest = (height * 0.58f).coerceAtLeast(SmallestGridCover)
    val wanted = lerp(SmallestGridCover, largest, look.sizeFraction) * aspect
    var columns = ((room + gap) / (wanted + gap)).roundToInt().coerceAtLeast(1)
    val tallest = (height - Space.x4 * 2 - under).coerceAtLeast(SmallestGridCover / 2)
    while (coverWidth(room, gap, columns) / aspect > tallest) columns++
    val cover = coverWidth(room, gap, columns)
    return GridMetrics(columns, cover, cover / aspect, under)
}

private fun coverWidth(room: Dp, gap: Dp, columns: Int) = (room - gap * (columns - 1)) / columns

internal data class CrossMetrics(
    /** System covers are square here, so the line reads as one even beam of plates. */
    val plate: Dp,
    val plateTop: Dp,
    val beam: Dp,
    val anchor: Dp,
    val listStart: Dp,
    val rowCover: Dp,
    val rowHeight: Dp,
)

internal fun crossMetrics(width: Dp, height: Dp, shelfFraction: Float, gamesFraction: Float): CrossMetrics {
    // A short screen gives the line half the height, or its plates would be too small to read.
    val line = height * if (height < 220.dp) 0.5f else 0.42f
    val largest = (line - EdgeRoom * 2) / Motion.FOCUS_SCALE
    val plate = lerp(largest * 0.8f, largest, shelfFraction)
    val anchor = anchorFor(width, plate)
    val rowCover = lerp(40.dp, 56.dp, gamesFraction)
        .coerceIn(24.dp, (height - line - Space.x3 - Space.x2 - OutlineRoom).coerceAtLeast(24.dp))
    return CrossMetrics(
        plate = plate,
        plateTop = (line - plate) / 2,
        beam = line,
        anchor = anchor,
        listStart = anchor - plate / 2,
        rowCover = rowCover,
        rowHeight = rowCover + Space.x2,
    )
}
