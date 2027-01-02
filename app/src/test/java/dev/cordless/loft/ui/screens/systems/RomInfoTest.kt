package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.play.GamePlay
import dev.cordless.loft.data.scrape.GameFacts
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.playtime.timeText
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RomInfoTest {
    @Test fun `older facts show just the year and never invent a subgenre or score`() {
        val info = RomInfo(GameFacts(year = 1998, description = "  ", genres = listOf("Puzzle", "Action")), Locale.US)
        assertNull(info.description)
        assertEquals("1998", info.release)
        assertEquals("Puzzle, Action", info.genre)
        assertTrue(R.string.rom_info_subgenre in info.missing)
        assertTrue(R.string.rom_info_rating in info.missing)
        assertTrue(R.string.rom_info_developer in info.missing)
        assertFalse(R.string.rom_info_release in info.missing)
    }

    @Test fun `complete facts keep the actual score date and paragraph breaks`() {
        val facts = GameFacts(description = " One\n\nTwo ", year = 2001, releaseDate = "2001-03-25",
            developer = "Dev", publisher = "Pub", genres = listOf("Sports"), subgenre = "Golf", players = "1–4", rating = 0.0)
        val info = RomInfo(facts, Locale.US)
        assertEquals("One\n\nTwo", info.description)
        assertEquals("Mar 25, 2001", info.release)
        assertEquals("0%", info.details.toMap()[R.string.rom_info_rating])
        assertEquals("Golf", info.details.toMap()[R.string.rom_info_subgenre])
        assertTrue(info.missing.isEmpty())
    }

    @Test fun `no facts and unknown length sessions are not presented as zeroes`() {
        val info = RomInfo(GameFacts(), Locale.US)
        assertTrue(info.details.isEmpty())
        assertTrue(R.string.rom_info_release in info.missing)
        assertNull(romPlaytime(GamePlay()))
        assertEquals(text(R.string.rom_info_unknown_time), romPlaytime(GamePlay(times = 1)))
        assertEquals(timeText(80_000), romPlaytime(GamePlay(times = 2, played = 80_000)))
    }

    @Test fun `Open edits once and Back stays with the menu stack`() {
        var edits = 0
        fun input(event: PadEvent) = romInfoInput(event, scroll = { PadResult.Ignored }) { edits++; PadResult.Opened }
        assertEquals(PadResult.Opened, input(PadEvent(PadAction.Open)))
        assertEquals(PadResult.Quiet, input(PadEvent(PadAction.Open, isRepeat = true)))
        assertEquals(PadResult.Ignored, input(PadEvent(PadAction.Back)))
        assertEquals(PadResult.Ignored, input(PadEvent(PadAction.Sort)))
        assertEquals(1, edits)
    }

    @Test fun `scrolling uses the reading pane and repeated edges stay quiet`() {
        fun input(action: PadAction, result: PadResult, repeat: Boolean = false) =
            romInfoInput(PadEvent(action, repeat), scroll = { result }, edit = { error("not editing") })
        assertEquals(PadResult.Moved, input(PadAction.Down, PadResult.Moved))
        assertEquals(PadResult.Moved, input(PadAction.PrevPage, PadResult.Moved))
        assertEquals(PadResult.Edge, input(PadAction.Up, PadResult.Edge))
        assertEquals(PadResult.Quiet, input(PadAction.Up, PadResult.Edge, repeat = true))
    }
}