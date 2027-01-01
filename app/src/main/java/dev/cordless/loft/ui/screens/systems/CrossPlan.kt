package dev.cordless.loft.ui.screens.systems

import kotlin.math.ceil
import kotlin.math.roundToInt

/** A vertical strip with the selected game on the same baseline, even at the ends. */
internal class CrossPlan(
    override val count: Int,
    private val rowWidth: Float,
    private val rowHeight: Float,
    gap: Float,
    viewport: Float,
) : FieldPlan {
    override val vertical = true
    private val pitch = rowHeight + gap
    private val centerTop = (viewport - rowHeight) / 2
    private val reach = ceil(viewport / (2 * pitch)).toInt() + 1
    private val end = (count - 1).coerceAtLeast(0).toFloat()

    override fun width(index: Int) = rowWidth
    override fun height(index: Int) = rowHeight
    override fun left(index: Int, at: Float) = 0f
    override fun top(index: Int, at: Float) = centerTop + (index - at) * pitch
    override fun window(at: Float): IntRange {
        val middle = at.roundToInt()
        return (middle - reach).coerceAtLeast(0)..(middle + reach).coerceAtMost(count - 1)
    }

    override fun rest(focus: Int, from: Float) = focus.toFloat().coerceIn(0f, end)
    override fun dragged(at: Float, by: Float) = (at - by / pitch).coerceIn(0f, end)
    override fun settle(at: Float) = at.coerceIn(0f, end).roundToInt().toFloat()
    override fun focusAt(at: Float, focus: Int) = if (count == 0) focus else settle(at).toInt()
}