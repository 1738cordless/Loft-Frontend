package dev.cordless.loft.data.scrape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkMatchesTest {
    private fun game(id: String, title: String) = Candidate(ArtSource.SteamGridDb, id, listOf(title), null)

    @Test fun closestTitleOpensFirstAndAlternativesRemainAvailable() {
        val sequel = game("1", "Street Fighter 3")
        val exact = game("2", "Street Fighter 2")
        val query = GameQuery(cleanName("Street Fighter II (USA)"), "snes")
        assertEquals(listOf(exact, sequel), artworkMatches(query, listOf(sequel, exact, exact)))
    }

    @Test fun tiesKeepProviderOrderAndNoResultsStayEmpty() {
        val query = GameQuery(cleanName("Horizon"), "psx")
        val same = listOf(game("3", "Horizon"), game("2", "Horizon"))
        assertEquals(same, artworkMatches(query, same))
        assertTrue(artworkMatches(query, emptyList()).isEmpty())
    }
}