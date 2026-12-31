package dev.cordless.loft.ui.screens.setup

import dev.cordless.loft.core.input.PadAction
import kotlin.math.abs

/**
 * How focus walks over rows of boxes with different numbers of boxes in them. Going up and down it keeps
 * to the side it was on, so down and up again always ends where it began.
 */
class BoxWalk {
    private var aim: Float? = null

    /** The place that [action] leads to from [at], counted through all [rows], or null at an edge. */
    fun next(rows: List<Int>, at: Int, action: PadAction): Int? {
        var row = 0
        var first = 0
        while (row < rows.lastIndex && at >= first + rows[row]) first += rows[row++]
        val place = at - first
        val side = when (action) {
            PadAction.Left -> -1
            PadAction.Right -> 1
            else -> 0
        }
        if (side != 0) {
            if (place + side !in 0 until rows[row]) return null
            aim = middle(place + side, rows[row])
            return at + side
        }
        val target = when (action) {
            PadAction.Up -> row - 1
            PadAction.Down -> row + 1
            else -> return null
        }
        if (target !in rows.indices || rows[target] == 0) return null
        val wanted = aim ?: middle(place, rows[row]).also { aim = it }
        val start = rows.take(target).sum()
        return start + (0 until rows[target]).minBy { abs(middle(it, rows[target]) - wanted) }
    }

    /** Focus was put somewhere by other means. */
    fun forget() { aim = null }

    private fun middle(place: Int, count: Int) = (place + 0.5f) / count
}

/** How many squares stand side by side, and how large they are. */
data class TileFit(val columns: Int, val side: Float)

/** The largest squares that let [count] of them fit into the room, never larger than [most]. */
fun fitTiles(count: Int, width: Float, height: Float, gap: Float, most: Float): TileFit {
    if (count <= 0) return TileFit(1, 0f)
    val all = (1..count).map { columns ->
        val lines = (count + columns - 1) / columns
        val side = minOf((width - gap * (columns - 1)) / columns, (height - gap * (lines - 1)) / lines, most)
        TileFit(columns, side.coerceAtLeast(0f))
    }
    // Hardly any smaller but in fewer lines is calmer: five in a row instead of three and two.
    val largest = all.maxOf { it.side }
    val large = all.filter { it.side >= largest * NEARLY }
    // And among those, lines of the same length: seven and seven instead of thirteen and one.
    val fewest = large.minOf { (count + it.columns - 1) / it.columns }
    return large.first { (count + it.columns - 1) / it.columns == fewest }
}

private const val NEARLY = 0.92f
