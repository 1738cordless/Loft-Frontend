package dev.cordless.loft.ui.screens.systems

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

internal const val CROSS_SCALE = 0.58f

/** At default size the outer two neighbours straddle the edges: one full card, three
 * neighbour heights (two whole and two halves), and the four gaps between them. */
internal fun crossHeight(viewport: Float, gap: Float, size: Float): Float =
    (viewport - 4 * gap) / (1f + 3 * CROSS_SCALE) * (0.8f + 0.3f * size)

/** Keep the selected platform or game on the same baseline, even at the ends. */
internal class CrossPlan(
    override val count: Int,
    private val rowWidth: Float,
    private val rowHeight: Float,
    gap: Float,
    viewport: Float,
    private val neighbourScale: Float = 1f,
) : FieldPlan {
    override val vertical = true
    private val pitch = rowHeight * neighbourScale + gap
    private val extraHalf = rowHeight * (1f - neighbourScale) / 2
    private val centerTop = (viewport - rowHeight) / 2
    private val reach = ceil(viewport / (2 * pitch)).toInt() + 1
    private val end = (count - 1).coerceAtLeast(0).toFloat()

    override fun width(index: Int) = rowWidth
    override fun height(index: Int) = rowHeight
    override fun left(index: Int, at: Float) = 0f
    override fun scale(index: Int, at: Float) = 1f - (1f - neighbourScale) * abs(index - at).coerceAtMost(1f)

    // Share the extra height between the two cards crossing the centre during a drag.
    override fun top(index: Int, at: Float): Float {
        val distance = index - at
        return centerTop + distance * pitch + distance.coerceIn(-1f, 1f) * extraHalf
    }
    override fun window(at: Float): IntRange {
        val middle = at.roundToInt()
        return (middle - reach).coerceAtLeast(0)..(middle + reach).coerceAtMost(count - 1)
    }

    override fun rest(focus: Int, from: Float) = focus.toFloat().coerceIn(0f, end)
    override fun dragged(at: Float, by: Float) = (at - by / pitch).coerceIn(0f, end)
    override fun settle(at: Float) = at.coerceIn(0f, end).roundToInt().toFloat()
    override fun focusAt(at: Float, focus: Int) = if (count == 0) focus else settle(at).toInt()
}