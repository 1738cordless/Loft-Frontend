package dev.cordless.loft.ui.screens.systems

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import dev.cordless.loft.core.settings.ShelfKind
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Platforms are always square tiles. */
internal const val SYSTEM_ASPECT = 1f
internal const val FOCUS_GAIN = 1.18f

/** The smallest cover that still holds readable words. */
private val SmallestCover = 96.dp

/** In a grid the smallest tile only has to be a clear target. A short screen still gets one good row. */
private val SmallestGridCover = 64.dp
private val LeastLargeCover = 112.dp

/** There a cover has to be large enough for its title, or a row of games would be a row of letters. */
private val SmallestOnShort = 88.dp
private val ShortScreen = 300.dp

/** How far the focus outline reaches past a cover, and a little air. */
internal val OutlineRoom = Size.focusReach
private val EdgeRoom = OutlineRoom + Space.x1

/** Even the closest leaves room for a focused cover to grow without its outline touching a neighbour. */
internal val CoverGap.dp: Dp
    get() = when (this) {
        CoverGap.Close -> Size.gap
        CoverGap.Normal -> Space.x4
        CoverGap.Wide -> Space.x6
    }

/** The Switch game shelf can spare one spacing step on tall boxes. Leave Wide deliberate and
 * keep at least half the air left after the outline, rounding and the pair's net [growth]. */
internal fun ShelfLook.shelfGap(name: String, aspect: Float, growth: Dp = 0.dp): Dp {
    val requested = gap.dp
    if (name != "games/switch" || shape != CoverShape.Box || aspect > 0.7f || gap == CoverGap.Wide) return requested
    val spare = requested - Size.focusReach - growth - Space.x1 / 2
    return requested - (spare / 2).coerceIn(0.dp, Space.x1)
}

internal data class CarouselBands(val covers: Covered, val logoTop: Dp, val logoHeight: Dp)

// The same bounds are used with and without artwork: a cache miss must never move the cursor.
internal fun carouselBands(height: Dp, safe: Covered, look: ShelfLook): CarouselBands {
    val room = (height - safe.top - safe.bottom).coerceAtLeast(0.dp)
    val band = min(room * 0.42f, (room - SmallestCover - EdgeRoom * 2).coerceAtLeast(0.dp))
    val logo = (band - Space.x4).coerceAtLeast(0.dp)
    return when (look.position) {
        RowPosition.Top -> CarouselBands(safe.copy(bottom = safe.bottom + band), height - safe.bottom - band + Space.x2, logo)
        RowPosition.Middle -> CarouselBands(safe, safe.top, 0.dp)
        RowPosition.Bottom -> CarouselBands(safe.copy(top = safe.top + band), safe.top + Space.x2, logo)
    }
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
    val byHeight = ((height - titleRoom - EdgeRoom * 2) / FOCUS_GAIN).coerceAtLeast(1.dp)
    val largest = min(byHeight, width * 0.36f / widest)
    val smallest = (largest * 0.46f).coerceAtLeast(SmallestCover).coerceAtMost(largest)
    val cover = lerp(smallest, largest, fraction)
    val extra = cover * (FOCUS_GAIN - 1f) / 2
    val y = (height - titleRoom - cover) / 2
    return CarouselMetrics(
        coverHeight = cover,
        top = y,
        anchor = rowAnchor(width, cover * widest, look.position),
        titleTop = cover + extra + OutlineRoom + Space.x1,
    )
}

/** The one square in front and the ones beside it. */
internal data class SpotlightMetrics(val big: Dp, val small: Dp, val gap: Dp)

/**
 * The square in front takes most of the height, and never so much of the width that its neighbours are
 * cut to slivers: at least most of one shows on each side.
 */
internal fun spotlightMetrics(
    width: Dp, height: Dp, look: ShelfLook, titleLine: Dp, fraction: Float = look.sizeFraction, kind: ShelfKind = ShelfKind.Straight,
): SpotlightMetrics {
    val titles = if (look.titles) (titleLine + GridTitleTop) * 2 else 0.dp
    val largest = min(height - titles - EdgeRoom * 2 - Space.x4, width * 0.54f).coerceAtLeast(1.dp)
    val big = lerp(largest * 0.51f, largest, fraction)
    return SpotlightMetrics(big, big * if (kind == ShelfKind.Turn) DOOR else NEIGHBOUR, look.gap.dp + Space.x2)
}

/** How large the squares beside the one in front are. */
private const val NEIGHBOUR = 0.56f
private const val DOOR = 0.7f

private fun anchorFor(width: Dp, widestCover: Dp): Dp =
    max(width / 3, Size.marginHands + OutlineRoom + widestCover * Motion.FOCUS_SCALE / 2)

internal fun rowAnchor(width: Dp, widestCover: Dp, position: RowPosition): Dp =
    if (position != RowPosition.Top) width / 2 else
        min(width / 2, max(width * 0.21f, Size.marginHands + OutlineRoom + widestCover * FOCUS_GAIN / 2))

internal val GridTitleTop = OutlineRoom + Space.x2

internal data class GridMetrics(val columns: Int, val coverWidth: Dp, val coverHeight: Dp, val under: Dp)

/**
 * Picks the number of columns whose covers come closest to the wanted size, then fills the width. Tall
 * and wide boxes get the same area as a square, so every shelf looks equally full. [height] is what can
 * be seen between the bars.
 */
internal fun gridMetrics(width: Dp, height: Dp, aspect: Float, look: ShelfLook, titleLine: Dp, gap: Dp = look.gap.dp): GridMetrics {
    val room = width - Size.marginHands * 2
    val under = if (look.titles) GridTitleTop + titleLine else 0.dp
    val largest = (height * 0.44f).coerceAtLeast(LeastLargeCover)
    // Squared, because the last steps are the ones that take a whole column away.
    val wanted = lerp(if (height < ShortScreen) SmallestOnShort else SmallestGridCover, largest, look.sizeFraction * look.sizeFraction) * sqrt(aspect)
    var columns = ((room + gap) / (wanted + gap)).roundToInt().coerceAtLeast(1)
    val tallest = (height - Space.x4 * 2 - under).coerceAtLeast(SmallestGridCover / 2)
    while (coverWidth(room, gap, columns) / aspect > tallest) columns++
    val cover = coverWidth(room, gap, columns)
    return GridMetrics(columns, cover, cover / aspect, under)
}

/** A platform with less than a line of games: they stand in the middle, as large as looks right, instead of small in a corner. */
internal fun GridMetrics.forFew(count: Int, width: Dp, height: Dp, aspect: Float, look: ShelfLook, gap: Dp = look.gap.dp): GridMetrics {
    if (count !in 1 until columns) return this
    val room = coverWidth(width - Size.marginHands * 2, gap, count)
    val tall = min(height * FEW_TALL, height - Space.x4 * 2 - under).coerceAtLeast(coverHeight)
    val cover = min(room, tall * aspect)
    return if (cover <= coverWidth) this.copy(columns = count) else GridMetrics(count, cover, cover / aspect, under)
}

private const val FEW_TALL = 0.52f

/** Real covers this close to the shape of the shelf are trimmed to it, so rows stay perfectly even. */
private const val NEAR = 0.1f

/** True when art of shape [art] may fill a card of shape [card]: at most a sliver of it is lost. */
internal fun fills(art: Float, card: Float) = abs(art / card - 1f) <= NEAR

/** The room a cover of shape [art] takes inside [cell]: its own shape, never cut and never boxed in. */
internal fun fitted(cell: DpSize, art: Float?): DpSize {
    if (art == null || !art.isFinite() || art <= 0f) return cell
    val shape = cell.width / cell.height
    return when {
        fills(art, shape) -> cell
        art > shape -> DpSize(cell.width, cell.width / art)
        else -> DpSize(cell.height * art, cell.height)
    }
}

/**
 * The shape a shelf is laid out for. Downloaded covers rarely have the shape of the box that stood in the
 * shop, so once a good part of the games has art, the most common shape of that art decides.
 */
internal fun shelfAspect(box: Float, art: List<Float>, games: Int): Float {
    if (art.isEmpty() || art.size * ENOUGH < games) return box
    return art.sorted()[art.size / 2].coerceIn(SaneShapes)
}

private const val ENOUGH = 3
private val SaneShapes = 0.5f..1.8f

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
