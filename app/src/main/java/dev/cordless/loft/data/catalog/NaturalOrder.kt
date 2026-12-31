package dev.cordless.loft.data.catalog

import java.text.Normalizer

/** Orders names the way people do: case does not matter, and "Part 2" comes before "Part 10". */
object NaturalOrder : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            if (a[i].isAsciiDigit() && b[j].isAsciiDigit()) {
                val endA = endOfNumber(a, i)
                val endB = endOfNumber(b, j)
                val byValue = compareNumbers(a.substring(i, endA), b.substring(j, endB))
                if (byValue != 0) return byValue
                i = endA
                j = endB
            } else {
                val byLetter = baseLetter(a[i]).compareTo(baseLetter(b[j]))
                if (byLetter != 0) return byLetter
                i++
                j++
            }
        }
        return (a.length - i).compareTo(b.length - j)
    }

    /** An accent does not send a name to the end of the list. */
    private fun baseLetter(letter: Char): Char =
        if (letter.code < 128) letter.lowercaseChar() else Normalizer.normalize(letter.toString(), Normalizer.Form.NFD).first().lowercaseChar()

    private fun Char.isAsciiDigit() = this in '0'..'9'

    private fun endOfNumber(text: String, start: Int): Int {
        var end = start
        while (end < text.length && text[end].isAsciiDigit()) end++
        return end
    }

    // Compared as text so that a very long number in a name can never overflow.
    private fun compareNumbers(a: String, b: String): Int {
        val left = a.trimStart('0')
        val right = b.trimStart('0')
        return if (left.length != right.length) left.length.compareTo(right.length) else left.compareTo(right)
    }
}
