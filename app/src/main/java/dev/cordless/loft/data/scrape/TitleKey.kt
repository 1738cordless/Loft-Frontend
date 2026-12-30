package dev.cordless.loft.data.scrape

import java.text.Normalizer
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * A title in the form it is compared in, never shown. Numbers are kept apart from the words, because one
 * other number makes it another game while one other word may only be another spelling.
 */
internal class TitleKey(val words: List<String>, val numbers: List<String>, val joined: String, val isUnspaced: Boolean)

/** The whole title, and the part before its subtitle when it has one. */
internal class TitleKeys(title: String) {
    private val parts = title.split(SubtitleBreak).filter { it.isNotBlank() }
    val whole = titleKey(title)
    val main = if (parts.size > 1) titleKey(parts.first()) else null
}

private val Accents = Regex("[\\u0300-\\u036f]")
private val Apostrophes = Regex("['\\u2019\\u2018`\\u00b4]")
private val Token = Regex("""\p{Nd}+|[\p{L}\p{M}]+""")
private val Letters = mapOf("\u00df" to "ss", "\u00e6" to "ae", "\u0153" to "oe", "\u00f8" to "o", "\u0142" to "l", "\u0111" to "d")
private val SmallWords = setOf("the", "a", "an", "and")
private val Roman = listOf(
    "i", "ii", "iii", "iv", "v", "vi", "vii", "viii", "ix", "x", "xi", "xii", "xiii", "xiv", "xv", "xvi", "xvii", "xviii", "xix", "xx",
).withIndex().associate { (place, text) -> text to (place + 1).toString() }

/** Both an ordinary letter and a ten. "Mega Man X" is not "Mega Man 10", "Final Fantasy X" is. */
private const val LETTER_TEN = "x"

internal fun titleKey(title: String): TitleKey {
    // Only Latin accents go. The marks of other scripts make other letters.
    var text = Normalizer.normalize(title, Normalizer.Form.NFKD).replace(Accents, "")
    text = Normalizer.normalize(text, Normalizer.Form.NFC).lowercase(Locale.ROOT).replace(Apostrophes, "")
        .replace("&", " and ").replace("+", " and ")
    Letters.forEach { (from, to) -> text = text.replace(from, to) }

    val tokens = Token.findAll(text).map { it.value }.toList()
    val words = mutableListOf<String>()
    val numbers = mutableListOf<String>()
    tokens.forEachIndexed { place, token ->
        // A lone letter after another lone letter is an acronym, and the first word is never a number.
        val mayCount = place > 0 && (token.length > 1 || tokens[place - 1].length > 1 || tokens[place - 1][0].isDigit())
        when {
            token[0].isDigit() -> numbers += token
            mayCount && token == LETTER_TEN && !tokens[place - 1][0].isDigit() -> numbers += token
            mayCount && token in Roman && token != LETTER_TEN -> numbers += Roman.getValue(token)
            else -> words += token
        }
    }
    val plain = words.filterNot { it in SmallWords }.ifEmpty { words }
    val unspaced = words.any { word -> word.any { it.isIdeographic() } }
    return TitleKey(plain, numbers, plain.joinToString(""), unspaced)
}

private fun Char.isIdeographic() = this in '\u3040'..'\u30ff' || this in '\u3400'..'\u9fff' || this in '\uac00'..'\ud7af'

internal enum class NumberMatch { Same, Alike, Different }

internal fun compareNumbers(a: List<String>, b: List<String>): NumberMatch {
    if (a == b) return NumberMatch.Same
    // The first of a series often gets its "1" only after the second one came out.
    val left = a.filter { it != "1" }
    val right = b.filter { it != "1" }
    if (left.size != right.size) return NumberMatch.Different
    var result = if (a.size == b.size) NumberMatch.Same else NumberMatch.Alike
    left.zip(right).forEach { (x, y) ->
        when {
            sameNumber(x, y) -> Unit
            (x == LETTER_TEN && y == "10") || (x == "10" && y == LETTER_TEN) -> result = NumberMatch.Alike
            else -> return NumberMatch.Different
        }
    }
    return result
}

/** "98" is "1998" and "06" is "2006", but only when written with two digits: 6 is not 2006. */
private fun sameNumber(a: String, b: String): Boolean {
    if (a == b || (a.isNumber() && b.isNumber() && a.trimStart('0') == b.trimStart('0'))) return true
    val short = if (a.length < b.length) a else b
    val long = if (a.length < b.length) b else a
    if (short.length != 2 || long.length != 4 || !short.isNumber() || !long.isNumber() || !long.endsWith(short)) return false
    return (long.startsWith("19") && short >= "70") || (long.startsWith("20") && short < "70")
}

private fun String.isNumber() = isNotEmpty() && all { it.isDigit() }

/** Above this only for titles that are word for word the same. A near miss must never be taken without a look. */
internal const val MOST_FOR_NEARLY = 0.88
private const val DIFFERENT_NUMBER = 0.3

/** How alike two titles are, from 0 to 1. */
fun titleSimilarity(a: String, b: String): Double = titleSimilarity(TitleKeys(a), TitleKeys(b))

internal fun titleSimilarity(a: TitleKeys, b: TitleKeys): Double {
    val whole = similarity(a.whole, b.whole)
    // "Contra III: The Alien Wars" and "Contra III". Without a number, the subtitle is what tells games of a series apart.
    val short = when {
        a.main != null && b.main == null -> a.main to b.whole
        a.main == null && b.main != null -> a.whole to b.main
        else -> return whole
    }
    val isSameSequel = short.first.numbers.isNotEmpty() && short.first.joined == short.second.joined &&
        compareNumbers(short.first.numbers, short.second.numbers) == NumberMatch.Same
    return if (isSameSequel) max(whole, 0.75) else whole
}

private fun similarity(a: TitleKey, b: TitleKey): Double {
    if (a.joined.isEmpty() && b.joined.isEmpty() && a.numbers.isEmpty()) return 0.0
    val numbers = compareNumbers(a.numbers, b.numbers)
    val words = wordSimilarity(a, b)
    return when (numbers) {
        NumberMatch.Same -> words
        NumberMatch.Alike -> min(words, if (LETTER_TEN in a.numbers || LETTER_TEN in b.numbers) MOST_FOR_NEARLY else 0.95)
        NumberMatch.Different -> min(words, DIFFERENT_NUMBER)
    }
}

private fun wordSimilarity(a: TitleKey, b: TitleKey): Double {
    if (a.joined == b.joined) return 1.0
    if (a.joined.isEmpty() || b.joined.isEmpty()) return 0.0
    val letters = 1.0 - editDistance(a.joined, b.joined).toDouble() / max(a.joined.length, b.joined.length)
    if (a.isUnspaced || b.isUnspaced) return min(letters, MOST_FOR_NEARLY)

    val left = a.words.toMutableList()
    val right = b.words.toMutableList()
    var matched = 0.0
    left.toList().forEach { word -> if (right.remove(word)) { left.remove(word); matched += 1.0 } }
    left.toList().forEach { word ->
        right.firstOrNull { isTypo(word, it) }?.let { right.remove(it); left.remove(word); matched += 0.9 }
    }
    val shared = 2 * matched / (a.words.size + b.words.size)
    val score = 0.7 * shared + 0.3 * letters
    // Each side has a word the other lacks: "Red Version" and "Blue Version".
    return min(if (left.isNotEmpty() && right.isNotEmpty()) score * 0.8 else score, MOST_FOR_NEARLY)
}

/** The first letter has to agree, or Wario would pass for Mario. */
private fun isTypo(a: String, b: String) = min(a.length, b.length) >= 5 && a[0] == b[0] && editDistance(a, b) == 1

internal fun editDistance(a: String, b: String): Int {
    var above = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val row = IntArray(b.length + 1)
        row[0] = i
        for (j in 1..b.length) {
            row[j] = minOf(above[j] + 1, row[j - 1] + 1, above[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        }
        above = row
    }
    return above[b.length]
}
