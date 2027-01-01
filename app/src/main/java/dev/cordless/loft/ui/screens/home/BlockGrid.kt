package dev.cordless.loft.ui.screens.home

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.domino
import dev.cordless.loft.ui.components.pageFoot
import dev.cordless.loft.ui.components.rememberEntrance
import dev.cordless.loft.ui.components.softFoot
import dev.cordless.loft.ui.components.softTop
import dev.cordless.loft.ui.screens.home.widgets.Skeleton
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlin.math.abs

/** Five in a row on the hands of a dual-screen device, and more where there is more width. */
private val LeastBlock = 74.dp
private val Gap = Space.x3

/** How many blocks of at least [least] fit in [width] with [gap] between them. */
internal fun columnsIn(width: Int, least: Int, gap: Int): Int = ((width + gap) / (least + gap)).coerceAtLeast(1)

/** More of them when a block would otherwise be higher than the [room] of a low tray, as long as they do not get tiny. */
internal fun columnsFor(columns: Int, width: Int, gap: Int, aspect: Float, room: Int): Int =
    (columns..columns + MOST_MORE).firstOrNull { (width - gap * (it - 1)) / it / aspect <= room } ?: columns

private const val MOST_MORE = 4

/** A screenful further, stopping at the first and last block. Null when there is nowhere left to go. */
internal fun pageStep(from: Int, count: Int, columns: Int, rows: Int, by: Int): Int? =
    (from + by * columns * rows).coerceIn(0, (count - 1).coerceAtLeast(0)).takeIf { it != from }

/**
 * A lazy grid of equal blocks that runs on behind the bars above and below it. [count] is null while it is not known.
 * [focus] is -1 when none of them has it. [aspect] is the width of a block divided by its height.
 */
@Composable
internal fun BlockGrid(
    count: Int?,
    focus: Int,
    active: Boolean,
    key: (Int) -> Any,
    onFit: (columns: Int, rows: Int) -> Unit,
    least: Dp = LeastBlock,
    aspect: Float = 1f,
    onTouchRest: ((Int) -> Unit)? = null,
    block: @Composable (index: Int, width: Dp, height: Dp, modifier: Modifier) -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val density = LocalDensity.current
    val gap = with(density) { Gap.roundToPx() }
    val footRoom = pageFoot
    val foot = with(density) { footRoom.roundToPx() }
    val room = constraints.maxWidth - with(density) { Size.marginHands.roundToPx() } * 2
    val columns = columnsFor(
        columnsIn(room, with(density) { least.roundToPx() }, gap), room, gap, aspect, constraints.maxHeight - foot - with(density) { Space.x4.roundToPx() } * 2,
    )
    // Worked out in whole pixels, so every block is exactly as wide as the next.
    val widthPx = (room - gap * (columns - 1)) / columns
    val heightPx = (widthPx / aspect).toInt()
    val rest = room - widthPx * columns - gap * (columns - 1)
    val margin = Size.marginHands + with(density) { rest.toDp() } / 2
    val rows = ((constraints.maxHeight - foot) / (heightPx + gap)).coerceAtLeast(1)
    SideEffect { onFit(columns, rows) }
    val width = with(density) { widthPx.toDp() }
    val height = with(density) { heightPx.toDp() }
    val grid = rememberLazyGridState(initialFirstVisibleItemIndex = (focus - columns).coerceAtLeast(0))
    val entering = rememberEntrance()
    // Read once: a grid that is scrolled while it opens must not draw all of its blocks again.
    val firstSeen = remember(grid) { grid.firstVisibleItemIndex }
    val reduced = Loft.reduceMotion
    val pad = LocalPadInUse.current
    LaunchedEffect(focus, count, columns, active, pad) { if (focus >= 0 && active && pad) grid.keepInView(focus, columns, reduced) }
    if (onTouchRest != null) {
        // A flick can leave the focused block off the screen. When it rests, one in sight takes over;
        // it never fights the finger or the controller.
        LaunchedEffect(grid, active, pad, focus, count) {
            if (active && !pad && focus >= 0) snapshotFlow { grid.isScrollInProgress }.collect { moving -> if (!moving) grid.inSight(focus)?.let(onTouchRest) }
        }
    }
    FocusArea(
        Modifier.fillMaxSize().softTop { grid.canScrollBackward }.softFoot().clipToBounds(),
        active && LocalHandsActive.current,
    ) {
        LazyVerticalGrid(
            GridCells.Fixed(columns), Modifier.fillMaxSize(), grid,
            PaddingValues(start = margin, end = margin, top = Space.x4, bottom = Space.x4 + footRoom),
            verticalArrangement = Arrangement.spacedBy(Gap), horizontalArrangement = Arrangement.spacedBy(Gap),
            userScrollEnabled = count != null,
        ) {
            if (count == null) items(columns * (rows + 1)) { Skeleton(Radius.md, Modifier.size(width, height)) }
            else items(count, key) { index -> Box { block(index, width, height, Modifier.domino(if (entering) index - firstSeen else null)) } }
        }
    }
}

/** Keeps one more row in sight on the side the focus is moving to, so it is clear what comes next. */
private suspend fun LazyGridState.keepInView(index: Int, columns: Int, jump: Boolean) {
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return scrollToItem((index - columns).coerceAtLeast(0))
    val top = layoutInfo.viewportStartOffset + layoutInfo.beforeContentPadding
    val bottom = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
    val height = item.size.height
    val margin = minOf(height / 2, ((bottom - top - height) / 2).coerceAtLeast(0))
    val by = when {
        item.offset.y - margin < top -> item.offset.y - margin - top
        item.offset.y + height + margin > bottom -> item.offset.y + height + margin - bottom
        else -> return
    }
    if (jump) scroll { scrollBy(by.toFloat()) } else animateScrollBy(by.toFloat(), Motion.focus())
}

/** The whole block nearest to [focus], or null when that one can be seen itself. */
private fun LazyGridState.inSight(focus: Int): Int? {
    val layout = layoutInfo
    val whole = layout.visibleItemsInfo.filter {
        it.offset.y >= layout.viewportStartOffset && it.offset.y + it.size.height <= layout.viewportEndOffset - layout.afterContentPadding
    }
    if (whole.any { it.index == focus }) return null
    return whole.minByOrNull { abs(it.index - focus) }?.index
}
