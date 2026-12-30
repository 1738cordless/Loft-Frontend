package dev.cordless.loft.data.browse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TitleIndexTest {
    private fun find(query: String, vararg titles: String) = TitleIndex(titles.toList()) { it }.find(query)

    @Test
    fun `case, accents and punctuation do not matter`() {
        listOf("pokedo", "POKÉDO", "pokédo ").forEach { assertEquals(listOf("Pokédo"), find(it, "Pokédo", "Other")) }
        assertEquals(listOf("Lina's Awakening"), find("linas awa", "Lina's Awakening"))
        assertEquals(listOf("Lina’s Awakening"), find("lina's", "Lina’s Awakening"))
        assertEquals(listOf("K-Type: Ω"), find("ktype", "K-Type: Ω"))
        assertEquals(listOf("Straße Ærø"), find("strasse aero", "Straße Ærø"))
        assertEquals(listOf("Clank & Bolt™"), find("clank and bolt", "Clank & Bolt™"))
    }

    @Test
    fun `words may come in any order and miss their endings`() {
        val title = "The Legend of Harbor: Lina's Awakening"
        listOf("harbor linas awakening", "awak harb", "legend of", "the leg").forEach { assertEquals(it, listOf(title), find(it, title)) }
        assertEquals(emptyList<String>(), find("arbor", title))
        assertEquals(emptyList<String>(), find("harbor harbor", title))
    }

    @Test
    fun `words written together or apart are the same`() {
        assertEquals(listOf("Megabolt 3"), find("mega bolt 3", "Megabolt 3"))
        assertEquals(listOf("Mega Bolt 3"), find("megabolt3", "Mega Bolt 3"))
    }

    @Test
    fun `initials find a game, with its number written either way`() {
        listOf("hq7", "harbor quest 7", "hq 7").forEach {
            assertEquals(it, listOf("Harbor Quest VII"), find(it, "Harbor Quest VII", "Harbor Quest VIII"))
        }
        // The letters of 8 begin with those of 7, so both stay until the player types on.
        assertEquals(listOf("Harbor Quest VII", "Harbor Quest VIII"), find("hqvii", "Harbor Quest VIII", "Harbor Quest VII"))
        assertEquals(listOf("Harbor Quest 7"), find("harbor quest vii", "Harbor Quest 7", "Harbor Quest 9"))
        assertEquals(listOf("Harbor: A Road to the Sea (USA)"), find("artts", "Harbor: A Road to the Sea (USA)"))
    }

    @Test
    fun `the closest match comes first`() {
        assertEquals(
            listOf("Anvil", "The Anvil", "Anvil Road 2", "Anvil Road 10", "Super Anvil", "Alpha Nova Vector Iris Lake", "Zephyr (Anvil Edition)"),
            find(
                "anvil", "Zephyr (Anvil Edition)", "Super Anvil", "Alpha Nova Vector Iris Lake",
                "Anvil Road 10", "Anvil Road 2", "The Anvil", "Anvil",
            ),
        )
        assertEquals(listOf("Anvil (Europe)", "Anvil Road"), find("anvil", "Anvil Road", "Anvil (Europe)"))
    }

    @Test
    fun `titles in other scripts are found from any place a word can begin`() {
        val titles = arrayOf("ハーバーの伝説", "Гавань Ёлка", "Λιμάνι Ήρωας", "항구 전설", "港口傳說")
        assertEquals(listOf("ハーバーの伝説"), find("伝説", *titles))
        assertEquals(listOf("ハーバーの伝説"), find("はーばー", *titles))
        assertEquals(listOf("ハーバーの伝説"), find("ﾊｰﾊﾞｰ", *titles))
        assertEquals(listOf("Гавань Ёлка"), find("елка", *titles))
        assertEquals(listOf("Λιμάνι Ήρωας"), find("ηρωασ", *titles))
        assertEquals(listOf("항구 전설"), find("전설", *titles))
        assertEquals(listOf("港口傳說"), find("傳", *titles))
    }

    @Test
    fun `a typing mistake still finds the game, but only when nothing fits exactly`() {
        val titles = arrayOf("Harbor Quest VII", "Harbour Road", "Lina's Awakening", "Megabolt 3", "Anvil", "Marina Racer")
        mapOf(
            "habror" to "Harbor Quest VII", "harbor qest" to "Harbor Quest VII", "awakning" to "Lina's Awakening", "awakeinng lina" to "Lina's Awakening",
            "megabollt" to "Megabolt 3", "anvli" to "Anvil", "marnia" to "Marina Racer",
        ).forEach { (typed, title) -> assertEquals(typed, title, find(typed, *titles).firstOrNull()) }
        assertEquals(listOf("Harbor Quest VII"), find("harbor", *titles))
        // Another number is another game, short words mean too little, and two mistakes in a short word are too many.
        listOf("megabolt 4", "anx", "axxil", "zanvil", "harbor harbor").forEach { assertEquals(it, emptyList<String>(), find(it, *titles)) }
    }

    @Test
    fun `odd queries and titles are harmless`() {
        listOf("", "  ", "!!!", "\uD83C").forEach { assertEquals(emptyList<String>(), find(it, "Anvil", "", "()", "???")) }
        assertEquals(listOf("(Demo) Anvil"), find("demo", "(Demo) Anvil"))
    }

    @Test
    fun `the limit and hidden games are respected`() {
        val index = TitleIndex((1..100).map { "Anvil $it" }) { it }
        assertEquals((1..5).map { "Anvil $it" }, index.find("anv", limit = 5))
        assertEquals(listOf("Anvil 2", "Anvil 4"), index.find("anv", limit = 2) { it.last().digitToInt() % 2 == 0 })
    }

    @Test
    fun `twenty thousand titles take well under a frame per letter`() {
        val random = Random(4)
        val words = List(3000) { String(CharArray(random.nextInt(3, 10)) { 'a' + random.nextInt(26) }) }
        val titles = List(20_000) { n -> List(random.nextInt(2, 7)) { words.random(random) }.joinToString(" ") + " $n (Europe)" }
        val began = System.nanoTime()
        val index = TitleIndex(titles) { it }
        println("built in ${(System.nanoTime() - began) / 1_000_000} ms")
        val typed = titles[1234].take(18).let { full -> (1..full.length).map(full::take) } + listOf("e", "s", "ab")
        // Other work on the machine only ever makes a run slower, so the fastest of many is the honest one.
        val best = typed.map { query ->
            (1..40).minOf {
                val start = System.nanoTime()
                index.find(query)
                System.nanoTime() - start
            }
        }
        println("slowest letter ${best.max() / 1000} us, mean ${best.average().toLong() / 1000} us")
        assertTrue("slowest letter took ${best.max() / 1000} us", best.max() < 8_000_000)
        assertTrue(titles[1234] in index.find(typed[17]))
        val mistyped = (1..20).minOf {
            val start = System.nanoTime()
            index.find("qwertzuiop asdfgh")
            index.find("abcdefgh")
            System.nanoTime() - start
        }
        println("mistyped ${mistyped / 1000} us")
        assertTrue("a mistyped search took ${mistyped / 1000} us", mistyped < 60_000_000)
    }
}
