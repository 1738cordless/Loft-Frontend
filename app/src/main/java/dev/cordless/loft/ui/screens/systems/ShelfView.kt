package dev.cordless.loft.ui.screens.systems

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** One level of covers, whether they are systems or games, so both share every view. */
internal class ShelfItems(
    /** Names the shelf, for remembering where it was scrolled to. */
    val name: String,
    /** Starts the key each cover is filed under in [CoverPlaces]. */
    val group: String,
    val count: Int,
    val focus: Int,
    val aspect: Float,
    val idOf: (Int) -> String,
    val titleOf: (Int) -> String,
    val onFocus: (Int) -> Unit,
    val onTap: (Int) -> Unit,
    val onHold: (Int) -> Unit,
    val onColumns: (Int) -> Unit,
    /** The colour of the platform a cover belongs to. The cursor takes it on. */
    val hueOf: (Int) -> Color,
    val cover: @Composable BoxScope.(Int, DpSize) -> Unit,
)

@Composable
internal fun ShelfView(items: ShelfItems, isGrid: Boolean, look: ShelfLook, places: CoverPlaces, active: Boolean) {
    if (items.count == 0) {
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            LoftText(stringResource(R.string.systems_no_games), Loft.type.body, color = Loft.colors.textSecondary)
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (isGrid) {
            GridShelf(items, look, places, active, maxWidth, maxHeight)
        } else {
            CarouselShelf(items, look, places, active, maxWidth, maxHeight)
        }
    }
}

@Composable
private fun labelLine(): Dp = with(LocalDensity.current) { Loft.type.label.lineHeight.toDp() }

@Composable
private fun CarouselShelf(items: ShelfItems, look: ShelfLook, places: CoverPlaces, active: Boolean, width: Dp, height: Dp) {
    val density = LocalDensity.current
    val line = labelLine()
    val fraction by animateFloatAsState(look.sizeFraction, Motion.focus(Loft.reduceMotion), label = "cover size")
    val metrics = carouselMetrics(width, height, items.aspect, look, line, fraction)
    val plan = remember(items.count, items.aspect, metrics, look.gap, width, density) {
        with(density) {
            CarouselPlan(
                List(items.count) { items.aspect }, metrics.coverHeight.toPx(), look.gap.dp.toPx(),
                metrics.anchor.toPx(), metrics.top.toPx(), width.toPx(),
            )
        }
    }
    val cover = DpSize(metrics.coverHeight * items.aspect, metrics.coverHeight)
    val titleWidth = width - metrics.anchor + cover.width / 2 - Size.marginHands
    FocusArea(Modifier.fillMaxSize(), active) {
        CoverField(plan, items.focus, items.name + "/row", places, items.idOf, items.onFocus) { index ->
            val focused = index == items.focus
            ShelfTile(items, index, places, Resting.Carousel, cover)
            if (look.titles) {
                val shown by animateFloatAsState(if (focused) 1f else 0f, Motion.fast(), label = "title")
                Title(
                    items.titleOf(index), focused,
                    Modifier
                        .offset(y = metrics.titleTop)
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .graphicsLayer { alpha = shown }
                        .widthIn(max = titleWidth),
                )
            }
        }
    }
}

@Composable
private fun GridShelf(items: ShelfItems, look: ShelfLook, places: CoverPlaces, active: Boolean, width: Dp, height: Dp) {
    val density = LocalDensity.current
    val line = labelLine()
    val metrics = gridMetrics(width, height, items.aspect, look, line)
    SideEffect { items.onColumns(metrics.columns) }
    val plan = remember(items.count, metrics, look.gap, height, density) {
        with(density) {
            GridPlan(
                count = items.count,
                columns = metrics.columns,
                cellWidth = metrics.coverWidth.toPx(),
                cellHeight = metrics.coverHeight.toPx(),
                under = metrics.under.toPx(),
                gapAcross = look.gap.dp.toPx(),
                gapDown = look.gap.dp.toPx(),
                startX = Size.marginHands.toPx(),
                padTop = Space.x4.toPx(),
                padBottom = Space.x4.toPx(),
                viewport = height.toPx(),
            )
        }
    }
    val cover = DpSize(metrics.coverWidth, metrics.coverHeight)
    FocusArea(Modifier.fillMaxSize(), active) {
        CoverField(
            plan, items.focus, items.name + "/grid", places, items.idOf, items.onFocus, Modifier.clipToBounds(),
        ) { index ->
            ShelfTile(items, index, places, Resting.Level, cover)
            if (look.titles) {
                Title(
                    items.titleOf(index), index == items.focus,
                    Modifier
                        .offset(y = metrics.coverHeight + GridTitleTop)
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .widthIn(max = metrics.coverWidth),
                )
            }
        }
    }
}

@Composable
private fun ShelfTile(items: ShelfItems, index: Int, places: CoverPlaces, resting: Resting, cover: DpSize) {
    val focused = index == items.focus
    CoverTile(
        items.group + items.idOf(index), places, current = focused, focused = focused, resting = resting,
        radius = coverRadius(cover), onTap = { items.onTap(index) }, onLongPress = { items.onHold(index) }, hue = items.hueOf(index),
    ) { items.cover(this, index, cover) }
}

@Composable
private fun Title(title: String, focused: Boolean, modifier: Modifier) =
    LoftText(title, Loft.type.label, modifier, if (focused) Loft.colors.textPrimary else Loft.colors.textSecondary)

