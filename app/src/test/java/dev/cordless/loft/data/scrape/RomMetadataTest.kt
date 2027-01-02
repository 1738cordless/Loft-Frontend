package dev.cordless.loft.data.scrape

import dev.cordless.loft.core.settings.LoftJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RomMetadataTest {
    @Test fun `old notes can gain a date without changing the player's saved year`() {
        val notes = LoftJson.decodeFromString(ScrapeNotes.serializer(), """{"facts":{"id":{"year":1997}}}""")
        val old = notes.facts.getValue("id")
        assertNull(old.releaseDay)
        val imported = GameFacts(year = 1997, releaseDate = "1997-09-28", rating = 0.0, subgenre = "Kart")
        assertEquals(imported, old.filledFrom(imported))
        assertEquals(imported, imported.filledFrom(GameFacts(rating = 1.0)))
        assertNull(GameFacts(year = 1998).filledFrom(imported).releaseDay)
        val saved = LoftJson.encodeToString(GameFacts.serializer(), imported)
        assertEquals(imported, LoftJson.decodeFromString(GameFacts.serializer(), saved))
    }

    @Test fun `a damaged day cannot contradict the release year`() {
        assertNull(GameFacts(year = 2003, releaseDate = "2004-04-02").releaseDay)
        assertNull(GameFacts(year = 2003, releaseDate = "2003-02-29").releaseDay)
        assertEquals("2003-02-28", GameFacts(year = 2003, releaseDate = "2003-02-28").releaseDay.toString())
    }
}