package dev.cordless.loft.data.browse

import java.text.Normalizer
import java.util.Locale

/**
 * A title the way search sees it: small letters without accents or gaps, and the places where a word
 * begins. Text in brackets (region, version, disc) comes last and counts for less.
 */
internal class FoldedTitle(main: List<String>, extra: List<String>) {
    val text: String = (main + extra).joinToString("")

    /** Where a match may begin. */
    val starts: IntArray

    /** How many of [starts] belong to the title itself, and where it stops. */
    val mainStarts: Int
    val mainLength: Int = main.sumOf { it.length }

    /** Where the title begins when "The" is not counted. */
    val afterArticle: Int = if (main.size > 1 && main[0] in articles) main[0].length else 0

    /** First letters, with numbers in full: "hq7". */
    val initials: String = main.joinToString("") { if (it[0].isDigit() || it in numerals) it else it.take(1) }

    init {
        val found = ArrayList<Int>(main.size + extra.size)
        var offset = 0
        var inMain = 0
        (main + extra).forEachIndexed { place, word ->
            word.forEachIndexed { i, letter ->
                val begins = i == 0 || letter.isUnspaced() || (letter.isDigit() && !word[i - 1].isDigit())
                if (begins) found += offset + i
            }
            offset += word.length
            if (place == main.lastIndex) inMain = found.size
        }
        starts = found.toIntArray()
        mainStarts = inMain
    }

    companion object {
        private val articles = setOf("the", "a", "an")
        private val numerals =
            "ii iii iv v vi vii viii ix x xi xii xiii xiv xv xvi xvii xviii xix xx".split(" ").withIndex().associate { it.value to "${it.index + 2}" }
        private val digits = numerals.entries.associate { it.value to it.key }

        /** One entry, or two when a number in the title can also be written the other way ("VII" and "7"). */
        fun of(title: String): List<FoldedTitle> {
            val bracket = title.indexOfAny(charArrayOf('(', '[')).let { if (it < 0) title.length else it }
            var main = foldWords(title.take(bracket))
            var extra = foldWords(title.drop(bracket))
            if (main.isEmpty()) {
                main = extra
                extra = emptyList()
            }
            if (main.isEmpty()) return emptyList()
            // A single letter at the front is a name far more often than a number.
            val other = main.mapIndexed { i, word -> if (i == 0) word else numerals[word] ?: digits[word] ?: word }
            return if (other == main) listOf(FoldedTitle(main, extra)) else listOf(FoldedTitle(main, extra), FoldedTitle(other, extra))
        }
    }
}

/** Splits text into words that compare equal however they were typed. */
internal fun foldWords(text: String): List<String> {
    val words = ArrayList<String>()
    val word = StringBuilder()
    fun finish() {
        if (word.isNotEmpty()) words += word.toString()
        word.clear()
    }
    for (letter in plain(text)) {
        when {
            letter in APOSTROPHES -> Unit
            letter == '&' -> {
                finish()
                words += "and"
            }
            letter.isPartOfWord() -> word.appendFolded(letter)
            else -> finish()
        }
    }
    finish()
    return words
}

private const val APOSTROPHES = "'\u2019\u2018\u02BC`\u00B4\u2032\u2122\u2120"

private fun plain(text: String): String {
    if (text.all { it.code < 0x80 }) return text.lowercase(Locale.ROOT)
    // Marks are taken off Latin, Greek and Cyrillic letters only. In other scripts they are part of the word.
    val apart = Normalizer.normalize(text.filter { it !in APOSTROPHES }, Normalizer.Form.NFKD).filter { it !in '\u0300'..'\u036F' }
    return Normalizer.normalize(apart, Normalizer.Form.NFC).lowercase(Locale.ROOT)
}

private fun Char.isPartOfWord() = isLetterOrDigit() || isSurrogate() ||
    category == CharCategory.NON_SPACING_MARK || category == CharCategory.COMBINING_SPACING_MARK

private fun StringBuilder.appendFolded(letter: Char) {
    when (letter) {
        'ß' -> append("ss")
        'æ' -> append("ae")
        'œ' -> append("oe")
        'þ' -> append("th")
        'ø' -> append('o')
        'ł' -> append('l')
        'đ', 'ð' -> append('d')
        'ı' -> append('i')
        'ς' -> append('σ')
        // Katakana becomes hiragana, since a keyboard may offer only one of them.
        in 'ァ'..'ヶ' -> append(letter - 0x60)
        else -> append(letter)
    }
}

/** Scripts written without spaces, where a word can begin at any letter. */
private fun Char.isUnspaced(): Boolean = this >= '\u0E00' && when (Character.UnicodeScript.of(code)) {
    Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA,
    Character.UnicodeScript.THAI, Character.UnicodeScript.LAO, Character.UnicodeScript.KHMER,
    Character.UnicodeScript.MYANMAR,
    -> true
    else -> false
}
