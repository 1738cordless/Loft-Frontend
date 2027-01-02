package dev.cordless.loft.ui.screens.systems

import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.core.settings.ShelfKind
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Where every cover sits and how far to scroll, in pixels, with no Compose in it so it can be
 * tested. Scroll positions ("at") are counted in covers or rows, not pixels: when covers change
 * size, the same position still points at the same cover and nothing drifts.
 */
internal interface FieldPlan {
    val count: Int
    val vertical: Boolean

    fun width(index: Int): Float
    fun height(index: Int): Float
    fun left(index: Int, at: Float): Float
    fun top(index: Int, at: Float): Float

    /** How large a cover is drawn at this position. Anything but 1 grows and shrinks around its own middle. */
    fun scale(index: Int, at: Float): Float = 1f

    /** How far a cover is turned away like an open door, and how far it leans to its side, in degrees. */
    fun turn(index: Int, at: Float): Float = 0f
    fun lean(index: Int, at: Float): Float = 0f

    /** The covers worth composing at this position: the visible ones plus a margin. */
    fun window(at: Float): IntRange

    /** Where the field comes to rest with [focus] focused, coming from [from]. */
    fun rest(focus: Int, from: Float): Float

    /** The position after a finger has pulled the field [by] pixels along its axis. */
    fun dragged(at: Float, by: Float): Float

    /** The tidy resting position nearest to wherever a finger let go. */
    fun settle(at: Float): Float

    /** Which cover should have focus when the field rests at [at] after a touch. */
    fun focusAt(at: Float, focus: Int): Int
}

/** One row. The focused cover always sits with its centre on [anchor]; the row moves instead. */
internal class CarouselPlan private constructor(
    override val count: Int,
    private val uniformWidth: Float,
    private val coverHeight: Float,
    gap: Float,
    private val anchor: Float,
    private val top: Float,
    private val viewport: Float,
    private val widths: FloatArray?,
) : FieldPlan {
    // Shelf art is fitted inside equal slots. Resizing the row needs only one width and pitch.
    constructor(count: Int, aspect: Float, coverHeight: Float, gap: Float, anchor: Float, top: Float, viewport: Float) :
        this(count, aspect * coverHeight, coverHeight, gap, anchor, top, viewport, null)

    constructor(aspects: List<Float>, coverHeight: Float, gap: Float, anchor: Float, top: Float, viewport: Float) :
        this(aspects.size, 0f, coverHeight, gap, anchor, top, viewport, FloatArray(aspects.size) { aspects[it] * coverHeight })

    override val vertical = false
    private val pitch = uniformWidth + gap
    private val centres = widths?.let { sizes ->
        var x = 0f
        FloatArray(sizes.size) { i ->
            val centre = x + sizes[i] / 2
            x += sizes[i] + gap
            centre
        }
    }

    override fun width(index: Int) = widths?.get(index) ?: uniformWidth
    override fun height(index: Int) = coverHeight
    override fun left(index: Int, at: Float): Float {
        val centres = centres ?: return anchor - uniformWidth / 2 + (index - at) * pitch
        return centres[index] - width(index) / 2 - centres.centreAt(at) + anchor
    }
    override fun top(index: Int, at: Float) = top

    override fun window(at: Float): IntRange {
        if (count == 0) return IntRange.EMPTY
        val margin = viewport / 2
        val middle = nearest(at)
        var first = middle
        while (first > 0 && left(first - 1, at) + width(first - 1) > -margin) first--
        var last = middle
        while (last < count - 1 && left(last + 1, at) < viewport + margin) last++
        return first..last
    }

    override fun rest(focus: Int, from: Float) = focus.toFloat()
    override fun settle(at: Float) = nearest(at).toFloat()
    override fun focusAt(at: Float, focus: Int) = nearest(at)

    override fun dragged(at: Float, by: Float): Float {
        if (count < 2) return 0f
        val centres = centres ?: return (at - by / pitch).coerceIn(0f, (count - 1).toFloat())
        val wanted = (centres.centreAt(at) - by).coerceIn(centres.first(), centres.last())
        val found = centres.binarySearch(wanted)
        if (found >= 0) return found.toFloat()
        val after = -found - 1
        val before = after - 1
        return before + (wanted - centres[before]) / (centres[after] - centres[before])
    }

    private fun nearest(at: Float) = at.roundToInt().coerceIn(0, (count - 1).coerceAtLeast(0))

    /** Between two covers the centre moves evenly, and past the ends it carries on at the same pace. */
    private fun FloatArray.centreAt(at: Float): Float {
        if (count < 2) return firstOrNull() ?: 0f
        val before = floor(at).toInt().coerceIn(0, count - 2)
        return this[before] + (this[before + 1] - this[before]) * (at - before)
    }
}

/**
 * One square in front and smaller ones at even distances to both sides. How large a square is depends only on
 * how far it stands from the middle, so it grows on its way in and shrinks on its way out, under a finger too.
 * [kind] says how the ones beside it stand.
 */
internal class SpotlightPlan(
    override val count: Int,
    private val big: Float,
    private val small: Float,
    gap: Float,
    private val anchor: Float,
    private val middle: Float,
    private val viewport: Float,
    private val kind: ShelfKind = ShelfKind.Straight,
) : FieldPlan {
    override val vertical = false

    // A square that is turned away looks narrower, so those stand closer together.
    private val narrow = if (kind == ShelfKind.Turn) TURNED else 1f
    private val first = (big + small * narrow) / 2 + gap
    private val rest = small * narrow + gap

    override fun width(index: Int) = big
    override fun height(index: Int) = big
    override fun left(index: Int, at: Float) = centre(index - at) - big / 2
    override fun top(index: Int, at: Float) = middle - big / 2 + if (kind == ShelfKind.Arc) big * HILL * (index - at) * (index - at) else 0f
    override fun scale(index: Int, at: Float): Float {
        // Complementary easing keeps the gap fixed as adjacent covers trade places.
        val t = abs(index - at).coerceAtMost(1f)
        return 1f + (small / big - 1f) * t * t * (3f - 2f * t)
    }
    override fun turn(index: Int, at: Float) = if (kind == ShelfKind.Turn) (index - at).coerceIn(-1f, 1f) * -OPEN else 0f
    override fun lean(index: Int, at: Float) = if (kind == ShelfKind.Arc) (index - at) * LEAN else 0f

    private fun centre(away: Float): Float {
        val steps = abs(away)
        return anchor + sign(away) * (if (steps <= 1f) steps * first else first + (steps - 1f) * rest)
    }

    override fun window(at: Float): IntRange {
        if (count == 0) return IntRange.EMPTY
        val reach = 1f + ((maxOf(anchor, viewport - anchor) + small - first) / rest).coerceAtLeast(0f) + 1f
        return floor(at - reach).toInt().coerceIn(0, count - 1)..ceil(at + reach).toInt().coerceIn(0, count - 1)
    }

    override fun rest(focus: Int, from: Float) = focus.toFloat()
    override fun settle(at: Float) = nearest(at).toFloat()
    override fun focusAt(at: Float, focus: Int) = nearest(at)
    override fun dragged(at: Float, by: Float) = (at - by / rest).coerceIn(0f, (count - 1).coerceAtLeast(0).toFloat())

    private fun nearest(at: Float) = at.roundToInt().coerceIn(0, (count - 1).coerceAtLeast(0))
}

/** How far the hill falls away at the first square beside the one in front, as a share of that one, and how far it leans. */
private const val HILL = 0.045f
private const val LEAN = 7f

/** How far a door stands open, and how wide it looks then. */
private const val OPEN = 48f
private const val TURNED = 0.74f

/** Equal cells in rows, scrolling up and down. With one column it is a plain list. */
internal class GridPlan(
    override val count: Int,
    val columns: Int,
    private val cellWidth: Float,
    private val cellHeight: Float,
    /** Room under each cover for its title. */
    private val under: Float,
    private val gapAcross: Float,
    private val gapDown: Float,
    private val startX: Float,
    private val padTop: Float,
    private val padBottom: Float,
    private val viewport: Float,
) : FieldPlan {
    override val vertical = true
    private val rows = (count + columns - 1) / columns
    private val pitch = cellHeight + under + gapDown
    private val content = padTop + rows * pitch - gapDown + padBottom
    private val end = ((content - viewport) / pitch).coerceAtLeast(0f)

    override fun width(index: Int) = cellWidth
    override fun height(index: Int) = cellHeight
    override fun left(index: Int, at: Float) = startX + (index % columns) * (cellWidth + gapAcross)
    override fun top(index: Int, at: Float) = rowTop(index / columns) - at * pitch

    override fun window(at: Float): IntRange {
        if (count == 0) return IntRange.EMPTY
        val first = floor(at - 1 - padTop / pitch).toInt().coerceIn(0, rows - 1)
        val last = ceil(at + viewport / pitch + 1).toInt().coerceIn(first, rows - 1)
        return first * columns..(last * columns + columns - 1).coerceAtMost(count - 1)
    }

    /** Only scrolls when it has to, and then by whole rows, so a row never rests half under a bar. */
    override fun rest(focus: Int, from: Float): Float {
        val row = focus / columns
        val least = (rowTop(row) + cellHeight + under + padBottom - viewport) / pitch
        return when {
            from > row -> row.toFloat()
            from < least -> ceil(least).coerceAtMost(row.toFloat())
            else -> from
        }.coerceIn(0f, end)
    }

    override fun dragged(at: Float, by: Float) = (at - by / pitch).coerceIn(0f, end)

    override fun settle(at: Float): Float {
        val row = at.roundToInt().toFloat()
        // The end is rarely a whole row, so it counts as a stop of its own.
        return if (abs(end - at) < abs(row - at)) end else row.coerceIn(0f, end)
    }

    override fun focusAt(at: Float, focus: Int): Int {
        if (count == 0) return focus
        if (rest(focus, at) == at) return focus
        val column = focus % columns
        return (0 until rows).map { (it * columns + column).coerceAtMost(count - 1) }
            .minBy { abs(rest(it, at) - at) + abs(it - focus) / (count * 1000f) }
    }

    private fun rowTop(row: Int) = padTop + row * pitch
}
