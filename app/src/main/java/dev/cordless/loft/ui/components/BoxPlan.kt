package dev.cordless.loft.ui.components

import androidx.compose.runtime.Immutable
import dev.cordless.loft.core.input.PadAction
import kotlin.math.roundToInt

/** What a line of a page is made of. Lines of different kinds never mix, and each kind has a height of its own. */
enum class BoxKind {
    /** The card that says what the page is about, from side to side. */
    Hero,
    Box,

    /** Everyday things: low pieces with a name beside their icon, fewer in a line than there are boxes. */
    Pill,
}

/** How many cells of a page's grid a box takes. */
@Immutable
data class BoxSpan(val cols: Int, val rows: Int, val kind: BoxKind = BoxKind.Box) {
    companion object {
        val One = BoxSpan(1, 1)
        val Wide = BoxSpan(2, 1)
        val Big = BoxSpan(2, 2)
        val Hero = BoxSpan(1, 1, BoxKind.Hero)
        val Pill = BoxSpan(1, 1, BoxKind.Pill)
    }
}

/** What the planner has to know about one thing on a page. A [isLabel] starts a new part under its name. */
data class BoxWish(val index: Int, val span: BoxSpan = BoxSpan.One, val enabled: Boolean = true, val isLabel: Boolean = false)

/**
 * Where a box lies, in cells. [index] is its place in the list it came from. On a page with pills the cells
 * are finer than the boxes, and [across] still says how many boxes wide it is.
 */
data class BoxCell(
    val index: Int, val col: Int, val row: Int, val cols: Int, val rows: Int, val enabled: Boolean = true,
    val kind: BoxKind = BoxKind.Box, val across: Int = cols,
) {
    val right get() = col + cols
    val bottom get() = row + rows
}

/** The focused box, and the column and row the player is following through wide and tall ones. */
data class BoxCursor(val index: Int, val col: Int, val row: Int)

/** A page laid out in cells. [labels] holds the row a part starts at and the place of its name in the list. */
data class BoxPlan(val columns: Int, val rows: Int, val cells: List<BoxCell>, val labels: List<Pair<Int, Int>>) {
    fun cellOf(index: Int): BoxCell? = cells.firstOrNull { it.index == index }

    fun kindOf(row: Int): BoxKind = cells.firstOrNull { row in it.row until it.bottom }?.kind ?: BoxKind.Box
    val hasHero get() = cells.any { it.kind == BoxKind.Hero }

    /** The cursor on box [index], kept in the column and row of [before] where that box allows it. */
    fun cursorOn(index: Int, before: BoxCursor? = null): BoxCursor? {
        val cell = cellOf(index) ?: return null
        if (before?.index == index) return before
        return BoxCursor(index, cell.col, cell.row)
    }

    /** Where a direction leads, or null at the edge of the page. Boxes that cannot be used are passed over. */
    fun move(from: BoxCursor, way: PadAction): BoxCursor? {
        val here = cellOf(from.index) ?: return null
        val others = cells.filter { it.enabled && it.index != here.index }
        return when (way) {
            PadAction.Left, PadAction.Right -> across(from, here, others, way == PadAction.Right)
            PadAction.Up, PadAction.Down -> along(from, others, here, way == PadAction.Down)
            else -> null
        }
    }

    private fun across(from: BoxCursor, here: BoxCell, others: List<BoxCell>, forward: Boolean): BoxCursor? {
        val line = from.row.coerceIn(here.row, here.bottom - 1)
        val ahead = others.filter { if (forward) it.col >= here.right else it.right <= here.col }
        fun gap(cell: BoxCell) = if (forward) cell.col - here.right else here.col - cell.right
        val next = ahead.filter { line in it.row until it.bottom }.minByOrNull(::gap)
            ?: ahead.filter { it.row < here.bottom && it.bottom > here.row }.minByOrNull(::gap)
            ?: return null
        return BoxCursor(next.index, if (forward) next.col else next.right - 1, line)
    }

    private fun along(from: BoxCursor, others: List<BoxCell>, here: BoxCell, down: Boolean): BoxCursor? {
        val ahead = others.filter { if (down) it.row >= here.bottom else it.bottom <= here.row }
        fun gap(cell: BoxCell) = if (down) cell.row - here.bottom else here.row - cell.bottom
        val nearest = ahead.minOfOrNull(::gap) ?: return null
        val next = ahead.filter { gap(it) == nearest }.minWith(compareBy({ away(it, from.col) }, { it.col }))
        return BoxCursor(next.index, from.col, if (down) next.row else next.bottom - 1)
    }

    /** How many columns a box is away from [col]; 0 when it covers it. */
    private fun away(cell: BoxCell, col: Int) = when {
        col < cell.col -> cell.col - col
        col >= cell.right -> col - cell.right + 1
        else -> 0
    }

    override fun toString(): String = (0 until rows).joinToString("\n") { row ->
        (0 until columns).joinToString(" ") { col ->
            cells.firstOrNull { col in it.col until it.right && row in it.row until it.bottom }?.index?.toString() ?: "."
        }
    }
}

/**
 * Lays boxes out from the top left, each in the first place it fits. Every part ends in a full row where
 * that can be done: single boxes at its end grow to double width until the row is closed.
 */
fun planBoxes(wishes: List<BoxWish>, columns: Int, pills: Int = PILLS): BoxPlan {
    val cells = mutableListOf<BoxCell>()
    val labels = mutableListOf<Pair<Int, Int>>()
    // Fine enough for boxes and pills to end at the same edge.
    val fine = if (wishes.any { it.span.kind == BoxKind.Pill }) commonMultiple(columns, pills) else columns
    var top = 0
    val part = mutableListOf<BoxWish>()
    fun close() {
        if (part.isEmpty()) return
        val kind = part.first().span.kind
        val inLine = when (kind) {
            BoxKind.Hero -> 1
            BoxKind.Box -> columns
            BoxKind.Pill -> pills
        }
        val placed = filled(closed(placed(part, inLine), inLine), inLine)
        placed.forEach {
            val scale = fine / inLine
            cells += it.copy(row = it.row + top, col = it.col * scale, cols = it.cols * scale, kind = kind, across = if (kind == BoxKind.Hero) columns else it.cols)
        }
        top += placed.maxOf { it.bottom }
        part.clear()
    }
    for (wish in wishes) {
        if (wish.isLabel) {
            close()
            labels += top to wish.index
        } else {
            if (part.isNotEmpty() && part.first().span.kind != wish.span.kind) close()
            part += wish
        }
    }
    close()
    // A name with nothing under it would hang below the page.
    return BoxPlan(fine, top, cells, labels.filter { it.first < top })
}

private fun commonMultiple(a: Int, b: Int): Int = (a..a * b step a).first { it % b == 0 }

/** Three pills stand side by side on the lower screen of a handheld. */
internal const val PILLS = 3

/** How many pills fit [width], both in the same unit, when one should be about [ideal] wide. */
internal fun pillsInLine(width: Float, ideal: Float, gap: Float): Int = ((width + gap) / (ideal + gap)).toInt().coerceIn(2, 5)

private fun placed(part: List<BoxWish>, columns: Int): List<BoxCell> {
    val taken = mutableSetOf<Pair<Int, Int>>()
    return part.map { wish ->
        val cols = wish.span.cols.coerceIn(1, columns)
        val rows = wish.span.rows.coerceAtLeast(1)
        fun fits(col: Int, row: Int) = (row until row + rows).all { r -> (col until col + cols).all { c -> (c to r) !in taken } }
        var at = 0
        while (at % columns + cols > columns || !fits(at % columns, at / columns)) at++
        val cell = BoxCell(wish.index, at % columns, at / columns, cols, rows, wish.enabled)
        for (r in cell.row until cell.bottom) for (c in cell.col until cell.right) taken += c to r
        cell
    }
}

/**
 * A box that has a line to itself takes all of it, unless the line is long and the box a small one. Beside a taller
 * box, the last one of a line reaches to the edge.
 */
private fun filled(cells: List<BoxCell>, columns: Int): List<BoxCell> = cells.map { cell ->
    val besides = cells.filter { it !== cell && cell.row in it.row until it.bottom }
    if (cell.rows == 1 && besides.any { it.rows > 1 } && besides.all { it.right <= cell.col }) return@map cell.copy(cols = columns - cell.col)
    val alone = cell.rows == 1 && cells.none { it !== cell && cell.row in it.row until it.bottom }
    if (alone && (cell.cols > 1 || columns <= SHORT_LINE)) cell.copy(col = 0, cols = columns) else cell
}

private const val SHORT_LINE = 3

private fun closed(cells: List<BoxCell>, columns: Int): List<BoxCell> {
    val last = cells.maxOf { it.bottom } - 1
    val row = cells.filter { last in it.row until it.bottom }.sortedBy { it.col }
    val free = columns - row.sumOf { it.cols }
    if (free <= 0) return cells
    if (cells.size == 1) return listOf(cells.single().copy(cols = columns))
    // Only a row whose room is all at its end can be closed, and a taller box may not be pushed under another.
    if (row.last().right != columns - free) return cells
    val growing = row.filter { it.rows == 1 && it.cols == 1 }.takeLast(free)
    // Growing a few and still leaving a hole looks like a mistake; an even row with room after it does not.
    if (growing.size < free || row.any { it.rows > 1 && it.col > growing.first().col }) return cells
    var shift = 0
    val moved = row.associate { cell ->
        val wide = if (cell in growing) 2 else cell.cols
        val next = cell.copy(col = cell.col + shift, cols = wide)
        shift += wide - cell.cols
        cell.index to next
    }
    return cells.map { moved[it.index] ?: it }
}

/** How many columns fit [width], both in the same unit, when a box should be about [ideal] wide. */
fun boxColumns(width: Float, ideal: Float, gap: Float): Int =
    ((width + gap) / (ideal + gap)).roundToInt().coerceIn(FEWEST, MOST)

/** Whether [cells] boxes can stand in one line of [width] without getting narrower than [least]. If not, the page scrolls instead. */
internal fun fitsInLine(width: Float, cells: Int, least: Float, gap: Float): Boolean = (width - gap * (cells - 1)) / cells >= least * NARROWEST

private const val NARROWEST = 0.9f

/** Choices of one thing: a single line while they fit, else two even ones. */
fun optionColumns(count: Int, most: Int): Int = when {
    count <= most -> count.coerceAtLeast(1)
    count <= most * 2 -> (count + 1) / 2
    else -> most
}

private const val FEWEST = 3
private const val MOST = 7
