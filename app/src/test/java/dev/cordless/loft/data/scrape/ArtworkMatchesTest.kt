package dev.cordless.loft.data.scrape

import dev.cordless.loft.data.catalog.SystemDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkMatchesTest {
    private fun game(id: String, title: String) = Candidate(ArtSource.SteamGridDb, id, listOf(title), null)
    private val psp = SystemDef("psp", "PlayStation Portable", "PSP", emptyList(), emptyList(), 0.58f)
    private val query = GameQuery(cleanName(psp.name), psp.id)

    @Test fun idsAreUniqueOnlyWithinOneProvider() {
        val grid = game("12", psp.name)
        val ii = grid.copy(source = ArtSource.IiDb)
        assertEquals(2, artworkMatches(query, listOf(ii, grid, ii), psp).size)
        val result = combinedMatches(query, listOf(Answer.Failed(ScrapeProblem.AccountRefused), Answer.Found(listOf(grid))), psp)
        assertEquals(Answer.Found(listOf(grid)), result)
        assertEquals(Answer.Failed(ScrapeProblem.Offline), combinedMatches(query, listOf(Answer.Failed(ScrapeProblem.Offline)), null))
    }

    @Test fun pspWithoutAConsoleRecordDoesNotOpenTetris() {
        val games = listOf(game("1", "Tetris"), game("2", "Tetris (PSP)"), game("3", "PlayStation Portable: Tetris"))
        assertEquals(emptyList<Candidate>(), artworkMatches(query, games, platform = psp))
    }

    @Test fun consoleNamesMatchAsWholeTitlesNotSubtitlesOrGameTags() {
        val consoles = listOf(game("1", "Sony PlayStation Portable (PSP)"), game("2", "psp"), game("3", "PlayStation Portable (Console)"))
        val exact = game("4", psp.name)
        val others = listOf(game("5", "PlayStation"), game("6", "PSP (Tetris)"), game("7", "Sony PlayStation Portable Games"))
        val matches = artworkMatches(query, others + consoles + exact + exact, platform = psp)
        assertEquals(exact, matches.first())
        assertEquals((consoles + exact).toSet(), matches.toSet())
        assertEquals(4, matches.size)
    }

    @Test fun editedConsoleSearchCannotTurnAGameIntoAnAlias() {
        val tetris = game("1", "Tetris").copy(titles = listOf("Tetris", "PSP"))
        val console = game("2", "Sony PSP")
        val edited = GameQuery(cleanName("Tetris"), psp.id)
        assertEquals(listOf(console), artworkMatches(edited, listOf(tetris, console), platform = psp))
    }

    @Test fun gameAndEditedSearchesOnPspKeepAlternatives() {
        val tetris = game("1", "Tetris")
        val sequel = game("2", "Tetris 2")
        assertEquals(listOf(tetris, sequel), artworkMatches(GameQuery(cleanName("Tetris"), psp.id), listOf(sequel, tetris)))
    }

    @Test fun generationNumbersAreRequiredAndBareNumbersAreNotConsoleNames() {
        val xbox = psp.copy(id = "xbox360", name = "Xbox 360", shortName = "360")
        val console = game("1", "Microsoft Xbox 360")
        val results = listOf(game("2", "360"), game("3", "Xbox"), game("4", "Xbox One"), console)
        assertEquals(listOf(console), artworkMatches(GameQuery(cleanName(xbox.name), xbox.id), results, xbox))
    }

    @Test fun regionalConsoleNamesDoNotLicenseUnrelatedGamesWithTheSameWord() {
        val megaDrive = psp.copy(id = "megadrive", name = "Mega Drive", shortName = "MD")
        val console = game("1", "Sega Genesis")
        val results = listOf(game("2", "Genesis"), game("3", "Sonic (Sega Genesis)"), console)
        assertEquals(listOf(console), artworkMatches(GameQuery(cleanName(megaDrive.name), megaDrive.id), results, megaDrive))
    }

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