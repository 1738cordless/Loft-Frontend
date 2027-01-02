package dev.cordless.loft.ui.screens.androidapps

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.launch.InstalledApps
import dev.cordless.loft.data.androidapps.QUICK_SLOTS
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.LoftTile
import dev.cordless.loft.ui.screens.home.widgets.AppIcon
import dev.cordless.loft.ui.screens.home.widgets.Skeleton
import dev.cordless.loft.ui.screens.home.widgets.hueOf
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlin.math.abs

/** LoftTile updates its callbacks mid-press. Cancel the gesture if its target changes. */
internal fun QuickGrid.touchKey(cell: QuickCell, pickingSlot: Int?) = Triple(cell, item(cell)?.key, pickingSlot)

/** Spread six pins across the tray. On short screens reserve the next line for Recent. */
internal fun quickSlotSize(width: Dp, room: Dp, side: Dp, heading: Dp): Dp {
    val ideal = (width - Size.gap * (QUICK_SLOTS - 1)) / QUICK_SLOTS
    val compact = (width - Space.x2 * (QUICK_SLOTS - 1)) / QUICK_SLOTS
    val aboveRecent = room - heading - side - Size.gap * 2
    return minOf(compact, maxOf(Size.touch, minOf(ideal, aboveRecent)))
}

/** Scroll as one surface: on short panels even the first row of All apps has room for its outline. */
@Composable
internal fun QuickRows(
    apps: InstalledApps,
    grid: QuickGrid?,
    pickingSlot: Int?,
    focus: QuickCell,
    modifier: Modifier,
    scroll: QuickScroll,
    onFit: (columns: Int, page: Int) -> Unit,
    onRest: (QuickCell) -> Unit,
    onTouch: (QuickCell, PadAction) -> Unit,
) = BoxWithConstraints(modifier.fillMaxSize()) {
    val gap = Size.gap
    val headingLine = Loft.type.headline.lineHeight
    val heading = with(LocalDensity.current) { headingLine.toDp() } + Space.x1
    val width = maxWidth - Space.x3 * 2
    val columns = ((width + gap) / (Size.touch + Space.x1 + gap)).toInt().coerceAtLeast(1)
    val side = (width - gap * (columns - 1)) / columns
    val room = maxHeight - Space.x3 * 2
    val slot = quickSlotSize(width, room, side, heading)
    val page = ((room + gap) / (side + gap)).toInt().coerceAtLeast(1)
    SideEffect { onFit(columns, page) }
    if (grid == null || grid.columns != columns) {
        Row(Modifier.fillMaxWidth().padding(Space.x3), Arrangement.SpaceBetween) {
            repeat(QUICK_SLOTS) { Skeleton(Radius.md, Modifier.size(slot)) }
        }
        return@BoxWithConstraints
    }
    if (grid.apps.all.isEmpty()) {
        LoftIcon(R.drawable.ic_app, Modifier.align(Alignment.Center), Size.iconLg, Loft.colors.textSecondary)
        return@BoxWithConstraints
    }
    key(grid.picking) {
        val target = grid.rowOf(focus)
        val start = scroll.start(grid, target)
        val list = rememberLazyListState(start.first, start.second)
        DisposableEffect(list, grid) {
            onDispose { scroll.save(grid, list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset) }
        }
        val sizes = with(LocalDensity.current) {
            QuickRowSizes(slot.roundToPx(), side.roundToPx(), heading.roundToPx(), gap.roundToPx())
        }
        val pad = LocalPadInUse.current
        val reduced = Loft.reduceMotion
        LaunchedEffect(list, grid, target, pad, maxHeight, sizes, reduced) {
            if (pad) list.reveal(grid.rows, sizes, target, reduced) else {
                snapshotFlow { list.isScrollInProgress }.collect { scrolling ->
                    if (!scrolling) {
                        val visible = list.layoutInfo
                        val nearest = visible.visibleItemsInfo.filter {
                            grid.rows.getOrNull(it.index)?.let { row -> row.count > 0 } == true &&
                                it.offset >= visible.viewportStartOffset && it.offset + it.size <= visible.viewportEndOffset
                        }.minByOrNull { abs(it.index - target) }
                        if (nearest != null && nearest.index != target) {
                            grid.rows.getOrNull(nearest.index)?.let { onRest(it.cell(focus.index % grid.columns)) }
                        }
                    }
                }
            }
        }
        FocusArea(Modifier.fillMaxSize().clipToBounds()) {
            LazyColumn(
                Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(Space.x3),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                items(grid.rows.size) { index ->
                    val row = grid.rows[index]
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        if (row.hasHeading) {
                            val label = if (row.section == QuickSection.Recent) R.string.quick_apps_recent else R.string.quick_apps_all
                            Row(Modifier.height(heading), Arrangement.spacedBy(gap), Alignment.CenterVertically) {
                                LoftText(stringResource(label), Loft.type.headline)
                                if (row.count == 0) {
                                    LoftText(stringResource(R.string.quick_apps_recent_empty), Loft.type.body, color = Loft.colors.textSecondary)
                                }
                            }
                        }
                        val pins = row.section == QuickSection.Pins
                        val spacing = if (pins) Arrangement.SpaceBetween else Arrangement.spacedBy(gap)
                        if (row.count > 0) Row(Modifier.fillMaxWidth(), horizontalArrangement = spacing) {
                            val size = if (pins) slot else side
                            repeat(row.count) { column ->
                                val cell = row.cell(column)
                                key(grid.touchKey(cell, pickingSlot)) {
                                    QuickTile(apps, grid, cell, focus == cell, size, onTouch)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Let the smaller rows show more icon without changing their slots or the six pins. */
internal val QuickSection.iconFrame: Dp
    get() = when (this) {
        QuickSection.Pins -> Size.frame
        QuickSection.Recent, QuickSection.All -> Size.frame * 2 / 3
    }

@Composable
private fun QuickTile(
    apps: InstalledApps, grid: QuickGrid, cell: QuickCell, focused: Boolean, side: Dp,
    onTouch: (QuickCell, PadAction) -> Unit,
) {
    val item = grid.item(cell)
    val frame = cell.section.iconFrame
    val label = item?.title ?: stringResource(R.string.quick_apps_slot, cell.index + 1)
    LoftTile(
        focused, onTap = { onTouch(cell, PadAction.Open) },
        onLongPress = { onTouch(cell, PadAction.Options) },
        modifier = Modifier.size(side).semantics { contentDescription = label },
        frame = frame,
        hue = item?.let { apps.hueOf(it.ref) },
    ) {
        if (item == null) LoftIcon(R.drawable.ic_plus, Modifier.align(Alignment.Center), Size.iconMd, Loft.colors.textSecondary)
        else AppIcon(apps, item.ref, side - frame * 2, 0.dp)
    }
}

private suspend fun LazyListState.reveal(rows: List<QuickRow>, sizes: QuickRowSizes, index: Int, reduced: Boolean) {
    // A fling can otherwise carry an already visible selection off screen after the first pad press.
    stopScroll()
    val layout = layoutInfo
    val first = layout.visibleItemsInfo.firstOrNull() ?: return
    if (first.index !in rows.indices || index !in rows.indices) return
    val top = layout.viewportStartOffset + layout.beforeContentPadding
    val bottom = layout.viewportEndOffset - layout.afterContentPadding
    val delta = sizes.distance(rows, first.index, first.offset - top, index, bottom - top)
    if (delta == 0) return
    if (reduced) scrollBy(delta.toFloat()) else animateScrollBy(delta.toFloat(), Motion.fast())
}