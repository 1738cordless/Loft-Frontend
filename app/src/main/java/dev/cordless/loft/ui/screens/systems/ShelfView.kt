package dev.cordless.loft.ui.screens.systems

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.data.scrape.platformArtId
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalUpperPanel
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.LocalDynamicOutline
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.softFoot
import dev.cordless.loft.ui.components.tileFrame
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
    /** The frame of a cover that brings its own colour for it. */
    val rimOf: @Composable (Int) -> Color? = { null },
    /** True for squares, which stand one large in front of the others in a row. */
    val spotlight: Boolean = false,
    /** Width divided by height of the real art on a cover. Null for one that fills its whole place. */
    val shapeOf: @Composable (Int) -> Float? = { null },
    val cover: @Composable BoxScope.(Int, DpSize) -> Unit,
)

/** What lies over the ends of a shelf. A grid scrolls on behind it; everything else stays between. */
internal data class Covered(val top: Dp = 0.dp, val bottom: Dp = 0.dp) {
    val padding get() = PaddingValues(top = top, bottom = bottom)
}

@Composable
internal fun ShelfView(
    items: ShelfItems,
    isGrid: Boolean,
    look: ShelfLook,
    places: CoverPlaces,
    active: Boolean,
    covered: Covered = Covered(),
) {
    if (items.count == 0) {
        Box(Modifier.fillMaxSize().padding(covered.padding), Alignment.Center) {
            LoftText(stringResource(R.string.systems_no_games), Loft.type.body, color = Loft.colors.textSecondary)
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize().then(if (isGrid && covered.bottom > 0.dp) Modifier.softFoot() else Modifier)) {
        val clean = look.browsingLook()
        val here = look.destination.shows(LocalUpperPanel.current, LocalSingleScreen.current, stage = false)
        val centered = isGrid || look.position == RowPosition.Middle
        val logoBand = if (here && centered) {
            ((maxHeight - covered.top - covered.bottom) * 0.2f).coerceAtLeast(0.dp)
        } else 0.dp
        val safe = covered.copy(top = covered.top + logoBand)
        val bands = carouselBands(maxHeight, safe, clean)
        val logoHeight = if (centered) logoBand else bands.logoHeight
        if (here && logoHeight > 0.dp && items.focus in 0 until items.count) {
            val id = items.idOf(items.focus)
            PanelMarquee(
                if (items.spotlight) platformArtId(id) else id, items.titleOf(items.focus),
                Modifier.align(Alignment.TopCenter).offset(y = if (centered) covered.top else bands.logoTop)
                    .size(maxWidth * 0.68f, logoHeight),
            )
        }
        if (isGrid) {
            BoxWithConstraints(Modifier.padding(top = logoBand).clipToBounds()) {
                GridShelf(items, if (items.spotlight) clean.copy(titles = false) else clean, places, active, maxWidth, maxHeight, covered)
            }
        } else {
            if (items.spotlight) {
                SpotlightShelf(items, look.copy(titles = false), places, active, maxWidth, maxHeight, bands.covers)
            } else {
                CarouselShelf(items, clean, places, active, maxWidth, maxHeight, bands.covers)
            }
        }
    }
}

@Composable
private fun labelLine(): Dp = with(LocalDensity.current) { Loft.type.label.lineHeight.toDp() }

@Composable
private fun CarouselShelf(items: ShelfItems, look: ShelfLook, places: CoverPlaces, active: Boolean, width: Dp, height: Dp, covered: Covered) {
    val density = LocalDensity.current
    val line = labelLine()
    val fraction by animateFloatAsState(look.sizeFraction, Motion.focus(Loft.reduceMotion), label = "cover size")
    val metrics = carouselMetrics(width, height - covered.top - covered.bottom, items.aspect, look, line, fraction)
    val cover = DpSize(metrics.coverHeight * items.aspect, metrics.coverHeight)
    // The centre grows into the gap, but its neighbour shrinks away from it.
    val growth = cover.width * ((FOCUS_GAIN + Resting.Carousel.scale) / 2 - 1f)
    val gap = look.shelfGap(items.name, items.aspect, growth)
    val plan = remember(items.count, items.aspect, metrics, covered, gap, width, density) {
        with(density) {
            CarouselPlan(
                items.count, items.aspect, metrics.coverHeight.toPx(), gap.toPx(),
                metrics.anchor.toPx(), (covered.top + metrics.top).toPx(), width.toPx(),
            )
        }
    }
    val titleWidth = width - metrics.anchor + cover.width / 2 - Size.marginHands
    FocusArea(Modifier.fillMaxSize(), active) {
        CoverField(plan, items.focus, items.name + "/row", places, items.idOf, items.onFocus) { index ->
            val focused = index == items.focus
            ShelfTile(items, index, places, Resting.Carousel, cover, Alignment.Center)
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

/** One large square in the middle and smaller ones running off to both sides, straight on the ground. */
@Composable
private fun SpotlightShelf(items: ShelfItems, look: ShelfLook, places: CoverPlaces, active: Boolean, width: Dp, height: Dp, covered: Covered) {
    val density = LocalDensity.current
    val fraction by animateFloatAsState(look.sizeFraction, Motion.focus(Loft.reduceMotion), label = "square size")
    val room = height - covered.top - covered.bottom
    val kind = Loft.recipe.shelf
    val metrics = spotlightMetrics(width, room, look, labelLine(), fraction, kind)
    val plan = remember(items.count, metrics, covered, room, width, density, kind, look.position) {
        with(density) {
            val shift = if (look.position == RowPosition.Bottom) {
                ((room - metrics.big) / 2 - Space.x4).coerceIn(0.dp, Space.x3)
            } else 0.dp
            SpotlightPlan(
                items.count, metrics.big.toPx(), metrics.small.toPx(), metrics.gap.toPx(),
                rowAnchor(width, metrics.big, look.position).toPx(), (covered.top + room / 2 + shift).toPx(), width.toPx(), kind,
            )
        }
    }
    val square = DpSize(metrics.big, metrics.big)
    FocusArea(Modifier.fillMaxSize(), active) {
        CoverField(plan, items.focus, items.name + "/spot", places, items.idOf, items.onFocus) { index ->
            val focused = index == items.focus
            ShelfTile(items, index, places, Resting.Spotlight, square, Alignment.Center, cardRadius(metrics.big))
            if (look.titles) {
                val shown by animateFloatAsState(if (focused) 1f else 0f, Motion.fast(), label = "title")
                LoftText(
                    items.titleOf(index), Loft.type.headline,
                    Modifier.offset(y = metrics.big + GridTitleTop).wrapContentSize(Alignment.TopCenter, unbounded = true)
                        .graphicsLayer { alpha = shown }.widthIn(max = width * 0.8f).titlePlate(),
                    align = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun GridShelf(items: ShelfItems, look: ShelfLook, places: CoverPlaces, active: Boolean, width: Dp, height: Dp, covered: Covered) {
    val density = LocalDensity.current
    val line = labelLine()
    val seen = height - covered.top - covered.bottom
    // Bound the focus growth before choosing columns. Keep the full vertical gap between rows.
    val growth = seen * items.aspect * ((Motion.FOCUS_SCALE - 1f) / 2)
    val gap = look.shelfGap(items.name, items.aspect, growth)
    val metrics = gridMetrics(width, seen, items.aspect, look, line, gap)
        .forFew(items.count, width, seen, items.aspect, look, gap)
    val isFew = items.count == metrics.columns
    val used = metrics.coverWidth * metrics.columns + gap * (metrics.columns - 1)
    SideEffect { items.onColumns(metrics.columns) }
    val plan = remember(items.count, metrics, covered, look.gap, gap, width, height, density) {
        with(density) {
            GridPlan(
                count = items.count,
                columns = metrics.columns,
                cellWidth = metrics.coverWidth.toPx(),
                cellHeight = metrics.coverHeight.toPx(),
                under = metrics.under.toPx(),
                gapAcross = gap.toPx(),
                gapDown = look.gap.dp.toPx(),
                startX = ((width - used) / 2).toPx(),
                padTop = (covered.top + if (isFew) maxOf(Space.x4, (seen - metrics.coverHeight - metrics.under) / 2) else Space.x4).toPx(),
                padBottom = (covered.bottom + Space.x3).toPx(),
                viewport = height.toPx(),
            )
        }
    }
    val cover = DpSize(metrics.coverWidth, metrics.coverHeight)
    FocusArea(Modifier.fillMaxSize(), active) {
        CoverField(
            plan, items.focus, items.name + "/grid", places, items.idOf, items.onFocus, Modifier.clipToBounds(),
            fadeLine = covered.top,
        ) { index ->
            ShelfTile(items, index, places, Resting.Level, cover, Alignment.BottomCenter)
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
private fun BoxScope.ShelfTile(
    items: ShelfItems, index: Int, places: CoverPlaces, resting: Resting, cell: DpSize, align: Alignment, radius: Dp? = null,
) {
    val focused = index == items.focus
    // The outline goes around the art itself. In a grid all art stands on one line, like boxes on a shelf.
    val cover = fitted(cell, items.shapeOf(index))
    val frame = if (items.spotlight) 0.dp else tileFrame(minOf(cover.width, cover.height))
    // A dynamic outline takes the colour of the picture it stands on.
    val art = if (focused && !items.spotlight && LocalDynamicOutline.current) rememberArt(items.idOf(index), GameArt).firstOrNull()?.colour else null
    CoverTile(
        items.group + items.idOf(index), places, current = focused, focused = focused, resting = resting,
        radius = radius ?: if (items.spotlight) cardRadius(minOf(cover.width, cover.height)) else coverRadius(cover), onTap = { items.onTap(index) }, onLongPress = { items.onHold(index) },
        modifier = if (cover == cell) Modifier else Modifier.align(align).size(cover), hue = art?.let { Color(it).copy(alpha = 1f) } ?: items.hueOf(index),
        frame = frame, rim = if (items.spotlight) null else items.rimOf(index), edgeToEdge = items.spotlight,
    ) { items.cover(this, index, DpSize(cover.width - frame * 2, cover.height - frame * 2)) }
}

@Composable
private fun Title(title: String, focused: Boolean, modifier: Modifier) =
    LoftText(title, Loft.type.label, modifier.titlePlate(), if (focused) Loft.colors.textPrimary else Loft.colors.textSecondary)

/** True while a picture of the player's library is behind the shelf instead of the theme's own ground. */
internal val LocalOnPicture = compositionLocalOf { false }

/** On a picture a title lies on a plate of its own, so it can be read whatever is behind it. It takes no room for that. */
@Composable
private fun Modifier.titlePlate(): Modifier {
    if (!LocalOnPicture.current) return this
    val face = Loft.colors.bgRaised
    return drawBehind {
        val (side, high) = Space.x2.toPx() to Size.rim.toPx()
        drawRoundRect(
            face, Offset(-side, -high), androidx.compose.ui.geometry.Size(size.width + side * 2, size.height + high * 2), CornerRadius(size.height / 2 + high), alpha = 0.92f,
        )
    }
}
