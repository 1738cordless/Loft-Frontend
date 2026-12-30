package dev.cordless.loft.data.scrape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchingTest {
    private fun query(name: String, system: String = "snes") = GameQuery(cleanName(name), system)
    private fun offer(title: String, id: String = title, same: Boolean? = true, year: Int? = null, regions: Set<Region> = emptySet()) =
        Candidate(ArtSource.ScreenScraper, id, listOf(title), same, year, regions)

    private fun certainty(name: String, vararg titles: String) = judge(query(name), titles.map { offer(it) }).certainty

    @Test fun `other spellings of the same title are sure`() {
        listOf(
            "Legend of Zelda, The - A Link to the Past (USA)" to "The Legend of Zelda: A Link to the Past",
            "Final Fantasy VII (USA)" to "Final Fantasy 7",
            "Street Fighter II (USA)" to "Street Fighter 2",
            "Pokemon - Red Version (USA)" to "Pok\u00e9mon Red Version",
            "Pac-Man (USA)" to "Pacman",
            "Sonic & Knuckles (World)" to "Sonic and Knuckles",
            "Tony Hawk's Pro Skater 2" to "Tony Hawks Pro Skater 2",
            "Grand Theft Auto V" to "Grand Theft Auto 5",
            "FIFA 98" to "FIFA 1998",
            "FIFA 06" to "FIFA 2006",
            "Mega Man X (USA)" to "MegaMan X",
            "Alien 3 (USA)" to "Alien\u00b3",
            "\u30bc\u30eb\u30c0\u306e\u4f1d\u8aac" to "\u30bc\u30eb\u30c0\u306e\u4f1d\u8aac",
        ).forEach { (file, title) -> assertEquals("$file / $title", Certainty.Sure, certainty(file, title)) }
    }

    @Test fun `another number is never the same game`() {
        listOf(
            "Super Mario Bros. 2" to "Super Mario Bros. 3", "Super Mario Bros. 3" to "Super Mario Bros.",
            "Final Fantasy VI" to "Final Fantasy VII", "Final Fantasy IV" to "Final Fantasy VI", "Final Fantasy" to "Final Fantasy II",
            "Mega Man X4" to "Mega Man X5", "Mega Man X" to "Mega Man", "Mega Man X" to "Mega Man X2",
            "Final Fantasy X" to "Final Fantasy X-2", "Street Fighter II" to "Street Fighter III",
            "FIFA 98" to "FIFA 99", "1942" to "1943", "Gran Turismo 6" to "Gran Turismo 2006", "Part II" to "Part III",
            "Contra III - The Alien Wars" to "Contra", "Resident Evil 2" to "Resident Evil 3: Nemesis",
            "Pokemon X" to "Pokemon Y", "Final Fantasy V Advance" to "Final Fantasy VI Advance",
            "\u30ed\u30c3\u30af\u30de\u30f32" to "\u30ed\u30c3\u30af\u30de\u30f33",
        ).forEach { (file, title) ->
            assertEquals("$file / $title", Certainty.Unmatched, certainty(file, title))
            assertEquals("$title / $file", Certainty.Unmatched, certainty(title, file))
        }
    }

    @Test fun `near misses are never sure`() {
        listOf(
            "Pokemon Red Version" to "Pokemon Blue Version", "Super Mario Land" to "Super Wario Land",
            "Mega Man X" to "Mega Man 10", "Pokemon Red" to "Pokemon Red Version", "Super Mario Bros" to "Super Mario Bros Deluxe",
            "Contra III - The Alien Wars" to "Contra III", "Donkey Kong Country" to "Donkey Kong Country Returns",
        ).forEach { (file, title) -> assertTrue("$file / $title", certainty(file, title) != Certainty.Sure) }
        assertEquals(Certainty.Check, certainty("Contra III - The Alien Wars", "Contra III"))
        assertEquals(Certainty.Check, certainty("Pokemon Red", "Pokemon Red Version"))
        assertEquals(Certainty.Unmatched, certainty("Castlevania", "Castlevania: Symphony of the Night"))
        assertEquals(Certainty.Unmatched, certainty("Tetris", "Columns"))
    }

    @Test fun `a first game may have a one`() {
        assertEquals(Certainty.Sure, certainty("Final Fantasy", "Final Fantasy I"))
        assertEquals("a", judge(query("Final Fantasy"), listOf(offer("Final Fantasy I", "b"), offer("Final Fantasy", "a"))).chosen?.id)
    }

    @Test fun `another system never matches`() {
        assertEquals(0.0, matchScore(query("Tetris"), offer("Tetris", same = false)), 0.0)
        assertEquals(0.0, matchScore(query("Tetris"), offer("Tetris", same = false).copy(isByHash = true)), 0.0)
    }

    @Test fun `without a system the title alone can still be enough`() {
        assertEquals(Certainty.Sure, judge(query("Chrono Trigger"), listOf(offer("Chrono Trigger", same = null))).certainty)
    }

    @Test fun `two games with one name have to be checked, unless the year tells them apart`() {
        val both = listOf(offer("Tetris", "1", null, 1989), offer("Tetris", "2", null, 2006))
        assertEquals(Certainty.Check, judge(query("Tetris"), both).certainty)
        val verdict = judge(query("Tetris (2006)(Maker)"), both)
        assertEquals("2" to Certainty.Sure, verdict.chosen?.id to verdict.certainty)
    }

    @Test fun `the region breaks a tie but proves nothing`() {
        val both = listOf(offer("Contra", "eu", regions = setOf(Region.Europe)), offer("Contra", "us", regions = setOf(Region.Usa)))
        assertEquals("us", judge(query("Contra (USA)"), both).chosen?.id)
        assertTrue(matchScore(query("Pokemon Red (USA)"), offer("Pokemon Red Version", regions = setOf(Region.Usa))) < SURE_FROM)
    }

    @Test fun `the best of several names counts`() {
        val candidate = offer("Akumajou Dracula X").copy(titles = listOf("Akumajou Dracula X", "Castlevania: Dracula X"))
        assertEquals(Certainty.Sure, judge(query("Castlevania - Dracula X (USA)"), listOf(candidate)).certainty)
    }

    @Test fun `nothing found is unmatched`() {
        assertNull(judge(query("Tetris"), emptyList()).chosen)
        val verdict = judge(query("Tetris"), listOf(offer("Columns")))
        assertNull(verdict.chosen)
        assertEquals("the player can still pick it", 1, verdict.ranked.size)
    }

    @Test fun `media of the right region and size is preferred`() {
        fun cover(address: String, region: Region?, width: Int = 0, rank: Int = 0) =
            MediaOption(ArtSource.ScreenScraper, MediaKind.Cover, address, region, width, width, rank)
        fun best(vararg options: MediaOption, regions: Set<Region> = setOf(Region.Europe)) =
            bestMedia(options.toList(), setOf(MediaKind.Cover), regions)[MediaKind.Cover]?.address
        assertEquals("eu", best(cover("us", Region.Usa), cover("eu", Region.Europe), cover("any", null)))
        assertEquals("us", best(cover("jp", Region.Japan), cover("us", Region.Usa), regions = emptySet()))
        assertEquals("us", best(cover("eu", Region.Europe, 90), cover("us", Region.Usa, 600)))
        assertEquals("first", best(cover("second", null, 600, 1), cover("first", null, 600, 0)))
        assertEquals(emptyMap<MediaKind, MediaOption>(), bestMedia(listOf(cover("a", null)), setOf(MediaKind.Hero), emptySet()))
    }
}
