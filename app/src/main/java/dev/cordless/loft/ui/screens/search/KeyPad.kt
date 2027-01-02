package dev.cordless.loft.ui.screens.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.input.PadAction

internal const val KEY_COLUMNS = 10

/** One key, [span] of the ten columns wide. */
internal sealed interface PadKey {
    val span: Int get() = 1

    data class Letter(val char: Char) : PadKey
    data class Space(override val span: Int) : PadKey
    data object Delete : PadKey
    data object Done : PadKey { override val span = 2 }
}

/** Keep Space on its own row, away from the shortcuts at the ends of the last letter row. */
private val keyRows: List<List<PadKey>> = listOf(
    "1234567890".map(PadKey::Letter),
    "qwertyuiop".map(PadKey::Letter),
    "asdfghjkl".map(PadKey::Letter),
    listOf(PadKey.Delete) + "zxcvbnm".map(PadKey::Letter) + PadKey.Done,
    listOf(PadKey.Space(6)),
)

/** What is being typed with the controller, and the key the outline is on. */
internal class KeyPad(initial: String = "", private val longest: Int = 40) {
    val rows = keyRows
    var text by mutableStateOf(initial.take(longest))
        private set
    var row by mutableIntStateOf(1)
        private set

    /** Half-column units let shorter rows sit centrally. Only a horizontal move
     * or tap changes this target, so moving up from Space finds the same letter again. */
    private var column by mutableIntStateOf(1)

    /** The key under the outline, by its place in the row. */
    val key: Int get() = placeAt(row, column)
    val focused: PadKey get() = rows[row][key]

    /** Physical left and top. The glyph profile changes the letters, never these actions. */
    fun keyFor(action: PadAction): PadKey? = when (action) {
        PadAction.Open -> focused
        PadAction.Favourite -> PadKey.Delete
        PadAction.Options -> PadKey.Done
        else -> null
    }

    /** Left and right run around the ends. False at the upper and lower edge. */
    fun move(action: PadAction): Boolean {
        if (rows[row].size == 1 && (action == PadAction.Left || action == PadAction.Right)) return false
        when (action) {
            PadAction.Left -> focus(row, (key - 1).mod(rows[row].size))
            PadAction.Right -> focus(row, (key + 1).mod(rows[row].size))
            PadAction.Up -> if (row > 0) row-- else return false
            PadAction.Down -> if (row < rows.lastIndex) row++ else return false
            else -> return false
        }
        return true
    }

    fun focus(row: Int, key: Int) {
        this.row = row
        val keys = rows[row]
        column = KEY_COLUMNS - keys.sumOf { it.span } + 2 * keys.take(key).sumOf { it.span } + keys[key].span
    }

    /** False when nothing changed: no room for another letter, or nothing left to take away. */
    fun type(key: PadKey): Boolean {
        val next = when (key) {
            is PadKey.Letter -> text + if (startsWord()) key.char.uppercaseChar() else key.char
            is PadKey.Space -> if (startsWord()) return false else "$text "
            PadKey.Delete -> text.dropLast(1)
            PadKey.Done -> return false
        }
        if (next.length > longest || next == text) return false
        text = next
        return true
    }

    private fun startsWord() = text.isEmpty() || text.last() == ' '

    private fun placeAt(row: Int, column: Int): Int {
        val keys = rows[row]
        var end = KEY_COLUMNS - keys.sumOf { it.span }
        // At an exact boundary favour the outer key.
        for ((index, key) in keys.withIndex()) {
            end += key.span * 2
            if (column < end || column == end && column <= KEY_COLUMNS) return index
        }
        return keys.lastIndex
    }
}
