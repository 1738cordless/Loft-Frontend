package dev.cordless.loft.data.scrape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameListTest {
    private fun parse(text: String) = parseGameList(text.toByteArray())

    @Test fun `a game with its facts and files is read`() {
        val list = parse(
            """<?xml version="1.0"?>
            <gameList><folder><path>./x</path></folder><game id="3"><path>./Star &amp; Moon.sfc</path><name>Star &amp; Moon</name>
            <desc>Two
lines</desc><releasedate>19950311T000000</releasedate><developer>Dev</developer><publisher>Pub</publisher>
            <genre>Action, Puzzle</genre><players>1-2</players><image>./images/a.png</image><thumbnail>./images/b.png</thumbnail>
            <marquee>./images/c.png</marquee><video>./videos/d.mp4</video><playcount>4</playcount></game></gameList>""",
        )!!
        assertTrue(list.isWhole)
        val game = list.entries.single()
        assertEquals("./Star & Moon.sfc", game.path)
        assertEquals(GameFacts("Star & Moon", "Two\nlines", 1995, "Dev", "Pub", listOf("Action", "Puzzle"), "1-2", releaseDate = "1995-03-11"), game.facts)
        assertEquals(
            mapOf(
                MediaKind.Cover to "./images/b.png", MediaKind.Screenshot to "./images/a.png",
                MediaKind.Logo to "./images/c.png", MediaKind.Video to "./videos/d.mp4",
            ),
            game.media,
        )
    }

    @Test fun `only an explicit subgenre and a normalized rating are recorded`() {
        val facts = parse("""<game><path>./one</path><genre>Action / Adventure</genre>
            <subgenre>Exploration</subgenre><rating>0.825</rating><releasedate>2000-02-29</releasedate></game>""")!!.entries.single().facts
        assertEquals(listOf("Action", "Adventure"), facts.genres)
        assertEquals("Exploration", facts.subgenre)
        assertEquals(0.825, facts.rating!!, 0.0)
        assertEquals("2000-02-29", facts.releaseDate)
    }

    @Test fun `a year is not a day and another genre is not a subgenre`() {
        for ((date, rating) in listOf("1995" to "NaN", "19950229T000000" to "-1", "19950000" to "8")) {
            val facts = parse("""<game><path>./two</path><genre>Action, Puzzle</genre>
                <releasedate>$date</releasedate><rating>$rating</rating></game>""")!!.entries.single().facts
            assertEquals(1995, facts.year)
            assertNull(facts.releaseDate)
            assertNull(facts.subgenre)
            assertNull(facts.rating)
        }
    }

    @Test fun `two top elements are fine`() {
        val text = """<?xml version="1.0"?><alternativeEmulator><label>x</label></alternativeEmulator><gameList><game><path>a.sfc</path></game></gameList>"""
        assertEquals(1, parse(text)?.entries?.size)
    }

    @Test fun `document types and entities are refused in every encoding`() {
        val attack = """<!DOCTYPE g [<!ENTITY e SYSTEM "file:///etc/hosts">]><gameList><game><path>&e;</path></game></gameList>"""
        assertNull(parse(attack))
        assertNull(parse(attack.lowercase()))
        assertNull(parseGameList(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + attack.toByteArray(Charsets.UTF_16LE)))
        assertNull(parseGameList(attack.toByteArray(Charsets.UTF_16LE)))
        // Says it is UTF-7, where the same text would look harmless.
        val hidden = """<?xml version="1.0" encoding="UTF-7"?>+ADwAIQ-DOCTYPE x+AD4-<gameList><game><path>a.sfc</path></game></gameList>"""
        assertEquals("a.sfc", parse(hidden)?.entries?.single()?.path)
        assertNull(parse("""<!ENTITY a "b"><gameList/>"""))
    }

    @Test fun `an unknown entity is not made up`() {
        assertNull(parse("""<gameList><game><path>&other;</path></game></gameList>"""))
    }

    @Test fun `a file that breaks off keeps what came before`() {
        val list = parse("""<gameList><game><path>a.sfc</path></game><game><path>b.s""")
        assertNotNull(list)
        assertFalse(list!!.isWhole)
        assertEquals(listOf("a.sfc"), list.entries.map { it.path })
    }

    @Test fun `limits hold`() {
        assertNull(parseGameList(ByteArray(MOST_GAME_LIST_BYTES + 1) { ' '.code.toByte() }))
        assertNull(parse("<a>".repeat(100_000)))
        val long = parse("<gameList><game><path>a.sfc</path><desc>${"x".repeat(100_000)}</desc></game></gameList>")!!
        assertEquals(GameFacts.LONGEST_TEXT, long.entries.single().facts.description?.length)
    }

    @Test fun `other files are not lists`() {
        assertNull(parse("not xml < at all"))
        assertNull(parseGameList(pngOf()))
        assertEquals(0, parse("")?.entries?.size)
        assertEquals(0, parse("<gameList/>")?.entries?.size)
        assertEquals("a game without a path is no use", 0, parse("<gameList><game><name>A</name></game></gameList>")?.entries?.size)
    }
}
