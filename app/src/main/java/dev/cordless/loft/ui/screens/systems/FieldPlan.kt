package dev.cordless.loft.ui.screens.systems

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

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
internal class CarouselPlan(
    aspects: List<Float>,
    private val coverHeight: Float,
    private val gap: Float,
    private val anchor: Float,
    private val top: Float,
    private val viewport: Float,
) : FieldPlan {
    override val count = aspects.size
    override val vertical = false
    private val widths = FloatArray(count) { aspects[it] * coverHeight }
    private val centres = FloatArray(count).also { centres ->
        var x = 0f
        for (i in centres.indices) {
            centres[i] = x + widths[i] / 2
            x += widths[i] + gap
        }
    }

    override fun width(index: Int) = widths[index]
    override fun height(index: Int) = coverHeight
    override fun left(index: Int, at: Float) = centres[index] - widths[index] / 2 - centreAt(at) + anchor
    override fun top(index: Int, at: Float) = top

    override fun window(at: Float): IntRange {
        if (count == 0) return IntRange.EMPTY
        val margin = viewport / 2
        val middle = nearest(at)
        var first = middle
        while (first > 0 && left(first - 1, at) + widths[first - 1] > -margin) first--
        var last = middle
        while (last < count - 1 && left(last + 1, at) < viewport + margin) last++
        return first..last
    }

    override fun rest(focus: Int, from: Float) = focus.toFloat()
    override fun settle(at: Float) = nearest(at).toFloat()
    override fun focusAt(at: Float, focus: Int) = nearest(at)

    override fun dragged(at: Float, by: Float): Float {
        if (count == 0) return 0f
        val wanted = (centreAt(at) - by).coerceIn(centres.first(), centres.last())
        val found = centres.binarySearch(wanted)
        if (found >= 0) return found.toFloat()
        val after = -found - 1
        val before = after - 1
        return before + (wanted - centres[before]) / (centres[after] - centres[before])
    }

    private fun nearest(at: Float) = at.roundToInt().coerceIn(0, (count - 1).coerceAtLeast(0))

    /** Between two covers the centre moves evenly, and past the ends it carries on at the same pace. */
    private fun centreAt(at: Float): Float {
        if (count < 2) return centres.firstOrNull() ?: 0f
        val before = floor(at).toInt().coerceIn(0, count - 2)
        return centres[before] + (centres[before + 1] - centres[before]) * (at - before)
    }
}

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

    /** A whole row around the focused one when there is room for it, and an even share when not. */
    private val margin = ((viewport - pitch) / 2).coerceIn(0f, pitch)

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

    override fun rest(focus: Int, from: Float): Float {
        val top = rowTop(focus / columns)
        val bottom = top + cellHeight + under
        val scroll = from * pitch
        val highest = (top - margin - padTop) / pitch
        val lowest = (bottom + margin + padBottom - viewport) / pitch
        return when {
            top - margin - padTop < scroll -> highest
            bottom + margin + padBottom > scroll + viewport -> lowest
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
