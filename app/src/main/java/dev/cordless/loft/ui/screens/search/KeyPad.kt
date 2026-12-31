package dev.cordless.loft.ui.screens.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.input.PadAction

/** One key, [span] of the ten columns wide. */
internal sealed interface PadKey {
    val span: Int get() = 1

    data class Letter(val char: Char) : PadKey
    data class Space(override val span: Int) : PadKey
    data object Delete : PadKey
    data object Done : PadKey
}

/** Four rows of ten columns. A page that needs a last word gets a key for it. */
internal fun keyRows(hasDone: Boolean): List<List<PadKey>> = listOf(
    "1234567890".map(PadKey::Letter),
    "qwertyuiop".map(PadKey::Letter),
    "asdfghjkl".map(PadKey::Letter) + PadKey.Delete,
    "zxcvbnm".map(PadKey::Letter) + if (hasDone) listOf(PadKey.Space(2), PadKey.Done) else listOf(PadKey.Space(3)),
)

/** What is being typed with the controller, and the key the outline is on. */
internal class KeyPad(hasDone: Boolean = false, initial: String = "", private val longest: Int = 40) {
    val rows = keyRows(hasDone)
    var text by mutableStateOf(initial.take(longest))
        private set
    var row by mutableIntStateOf(1)
        private set

    /** The column being followed, so passing over a wide key does not lose it. */
    private var column by mutableIntStateOf(0)

    /** The key under the outline, by its place in the row. */
    val key: Int get() = placeAt(row, column)
    val focused: PadKey get() = rows[row][key]

    /** Left and right run around the ends. False at the upper and lower edge. */
    fun move(action: PadAction): Boolean {
        when (action) {
            PadAction.Left -> column = startOf(row, (key - 1).mod(rows[row].size))
            PadAction.Right -> column = startOf(row, (key + 1).mod(rows[row].size))
            PadAction.Up -> if (row > 0) row-- else return false
            PadAction.Down -> if (row < rows.lastIndex) row++ else return false
            else -> return false
        }
        return true
    }

    fun focus(row: Int, key: Int) {
        this.row = row
        column = startOf(row, key)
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

    private fun startOf(row: Int, key: Int) = rows[row].take(key).sumOf { it.span }

    private fun placeAt(row: Int, column: Int): Int {
        var end = 0
        return rows[row].indexOfFirst { end += it.span; column < end }.coerceAtLeast(0)
    }
}
