package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.core.input.PadAction

/**
 * Where focus sits in a list of covers. [column] is the column the player was last in, so passing
 * through a short row does not lose their place.
 */
internal data class Cursor(val index: Int, val column: Int? = null)

/**
 * The one set of rules for moving through covers. Null means focus is at an edge in that direction.
 * Lists never wrap.
 */
internal fun step(view: LibraryView, from: Cursor, count: Int, columns: Int, action: PadAction): Cursor? = when (view) {
    LibraryView.Carousel -> when (action) {
        PadAction.Left -> stepLine(from, count, -1)
        PadAction.Right -> stepLine(from, count, 1)
        else -> null
    }
    // Within the cross this moves through the hanging games; its other axis changes system.
    LibraryView.Cross -> when (action) {
        PadAction.Up -> stepLine(from, count, -1)
        PadAction.Down -> stepLine(from, count, 1)
        else -> null
    }
    LibraryView.Grid -> stepGrid(from, count, columns.coerceAtLeast(1), action)
}

internal fun stepLine(from: Cursor, count: Int, by: Int): Cursor? =
    (from.index + by).takeIf { it in 0 until count }?.let { Cursor(it) }

private fun stepGrid(from: Cursor, count: Int, columns: Int, action: PadAction): Cursor? {
    val row = from.index / columns
    val column = from.index % columns
    val wanted = (from.column ?: column).coerceIn(0, columns - 1)
    return when (action) {
        PadAction.Left -> if (column == 0) null else Cursor(from.index - 1)
        PadAction.Right -> if (column == columns - 1 || from.index >= count - 1) null else Cursor(from.index + 1)
        PadAction.Up -> if (row == 0) null else Cursor((row - 1) * columns + wanted, wanted)
        PadAction.Down -> when {
            count == 0 || row == (count - 1) / columns -> null
            // The row below may be short: land on its last cover rather than refusing to move.
            else -> Cursor(((row + 1) * columns + wanted).coerceAtMost(count - 1), wanted)
        }
        else -> null
    }
}

/**
 * What the large badge says while a long list flies past: the first letter, or the position when
 * every name starts the same way and the letter would tell the player nothing. [ends] are the first
 * and last names of a list in name order.
 */
internal fun placeMark(ends: Pair<String, String>, name: String, index: Int): String {
    val first = initial(name)
    val allAlike = initial(ends.first) == first && initial(ends.second) == first
    return if (allAlike) (index + 1).toString() else first
}

private fun initial(name: String): String {
    val letter = name.trimStart().firstOrNull() ?: return "#"
    return if (letter.isLetter()) letter.uppercaseChar().toString() else "#"
}
