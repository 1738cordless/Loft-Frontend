package dev.cordless.loft.data.browse

import dev.cordless.loft.data.catalog.NaturalOrder

/**
 * Finds things by name while the player types: the start of any words in any order, words written
 * together or apart, or initials. When nothing fits, a typing mistake or two is forgiven. Building it takes a moment and searching does not, so build it off
 * the main thread, once per scan. It never changes afterwards.
 */
class TitleIndex<T>(items: List<T>, title: (T) -> String) {
    private class Entry<T>(val item: T, val titles: List<FoldedTitle>)

    // In order by name, so what matches equally well is already sorted.
    private val entries: List<Entry<T>> = items
        .map { title(it) to it }
        .sortedWith(compareBy(NaturalOrder) { it.first })
        .map { (name, item) -> Entry(item, FoldedTitle.of(name)) }

    /** The letters words begin with, as bits. Most titles are ruled out by this one number. */
    private val letters = LongArray(entries.size) { i ->
        entries[i].titles.fold(0L) { bits, title -> title.starts.fold(bits) { all, start -> all or bit(title.text[start]) } }
    }

    /** The best matches first. Empty when there is nothing to look for. */
    fun find(query: String, limit: Int = 50, isShown: (T) -> Boolean = { true }): List<T> {
        val words = foldWords(query)
        if (words.isEmpty()) return emptyList()
        val joined = words.joinToString("")
        // Longest first, so "ma mario" gives "Mario" to the word that needs it.
        val wanted = if (words.size == 1) words else words.sortedByDescending { it.length }
        val first = bit(joined[0])
        val found = List(Match.entries.size) { ArrayList<T>() }
        for (i in letters.indices) {
            if (letters[i] and first == 0L) continue
            val entry = entries[i]
            val match = entry.titles.mapNotNull { match(it, joined, wanted) }.minOrNull() ?: continue
            val equals = found[match.ordinal]
            if (equals.size < limit && isShown(entry.item)) equals += entry.item
        }
        return found.flatten().take(limit).ifEmpty { findNearly(wanted, limit, isShown) }
    }

    /** The fewest mistakes first. The first letter has to be right, and so do numbers: another number is another game. */
    private fun findNearly(wanted: List<String>, limit: Int, isShown: (T) -> Boolean): List<T> {
        if (wanted.none { mistakesIn(it) > 0 }) return emptyList()
        val needed = wanted.fold(0L) { bits, word -> bits or bit(word[0]) }
        val found = ArrayList<Pair<Int, T>>()
        for (i in letters.indices) {
            if (letters[i] and needed != needed) continue
            val entry = entries[i]
            val mistakes = entry.titles.mapNotNull { mistakes(it, wanted) }.minOrNull() ?: continue
            if (isShown(entry.item)) found += mistakes to entry.item
        }
        return found.sortedBy { it.first }.take(limit).map { it.second }
    }

    /** Null when a word fits nowhere. */
    private fun mistakes(title: FoldedTitle, wanted: List<String>): Int? {
        val used = mutableSetOf<Int>()
        return wanted.sumOf { word ->
            val allowed = mistakesIn(word)
            val (place, mistakes) = (0 until title.mainStarts)
                .filter { it !in used && title.text[title.starts[it]] == word[0] }
                .map { it to prefixMistakes(word, title.text, title.starts[it], allowed) }
                .minByOrNull { it.second }?.takeIf { it.second <= allowed } ?: return null
            used += place
            mistakes
        }
    }

    /** From best to worst. */
    private enum class Match { Whole, Beginning, Inside, Words, Initials, InitialsInside, Extra }

    private fun match(title: FoldedTitle, joined: String, wanted: List<String>): Match? {
        val text = title.text
        for (start in intArrayOf(0, title.afterArticle)) {
            if (text.startsWith(joined, start)) return if (start + joined.length == title.mainLength) Match.Whole else Match.Beginning
        }
        for (i in 0 until title.mainStarts) if (text.startsWith(joined, title.starts[i])) return Match.Inside
        val last = lastWordUsed(title, wanted)
        return when {
            last in 0 until title.mainStarts -> Match.Words
            joined.length > 1 && title.initials.startsWith(joined) -> Match.Initials
            joined.length > 1 && joined in title.initials -> Match.InitialsInside
            last >= 0 -> Match.Extra
            else -> null
        }
    }

    /** Gives every wanted word a place of its own. Returns the furthest one, or -1 when a word has none. */
    private fun lastWordUsed(title: FoldedTitle, wanted: List<String>): Int {
        var used = 0L
        var last = -1
        for (word in wanted) {
            val place = title.starts.indices.firstOrNull { i ->
                (i >= Long.SIZE_BITS || used and (1L shl i) == 0L) && title.text.startsWith(word, title.starts[i])
            } ?: return -1
            if (place < Long.SIZE_BITS) used = used or (1L shl place)
            last = maxOf(last, place)
        }
        return last
    }

    private fun mistakesIn(word: String): Int = when {
        word.length < 4 || word.any(Char::isDigit) -> 0
        word.length < 8 -> 1
        else -> 2
    }

    private fun bit(letter: Char): Long = 1L shl (letter.code and 63)
}

/**
 * How many letters are wrong, missing, extra or swapped with their neighbour when [word] should be the
 * beginning of [text] from [start]. Gives up above [most].
 */
internal fun prefixMistakes(word: String, text: String, start: Int, most: Int): Int {
    val length = minOf(word.length + most, text.length - start)
    var twoAbove = IntArray(length + 1)
    var above = IntArray(length + 1) { it }
    for (i in 1..word.length) {
        val row = IntArray(length + 1)
        row[0] = i
        for (j in 1..length) {
            val letter = text[start + j - 1]
            row[j] = minOf(above[j] + 1, row[j - 1] + 1, above[j - 1] + if (word[i - 1] == letter) 0 else 1)
            if (i > 1 && j > 1 && word[i - 1] == text[start + j - 2] && word[i - 2] == letter) row[j] = minOf(row[j], twoAbove[j - 2] + 1)
        }
        if (row.min() > most) return most + 1
        twoAbove = above
        above = row
    }
    return above.min()
}
