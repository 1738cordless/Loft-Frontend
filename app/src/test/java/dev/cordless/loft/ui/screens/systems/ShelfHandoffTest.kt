package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.data.browse.FAVOURITES_GROUP
import dev.cordless.loft.data.catalog.SampleLibrary
import dev.cordless.loft.data.catalog.SystemDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShelfHandoffTest {
    private fun library(view: LibraryView): LibraryState {
        val prefs = LibraryPrefs(shelf = ShelfLook(view = view)).with("a") {
            it.copy(look = it.look.copy(view = LibraryView.Cross))
        }
        val platforms = listOf("a", "b").map { SystemDef(it, it, it, listOf(it), listOf(it), 1f) }
        val entries = SampleLibrary { "Game $it" }.entriesFor(platforms)
        return LibraryState({ 0L }, {}).apply { load(entries, prefs) }
    }

    @Test fun `standalone cross still shows its games while folding back into the platform`() {
        val state = library(LibraryView.Carousel)
        state.openSystem()
        val games = state.gamePage()
        assertEquals(LibraryView.Cross to "a", games)
        state.back()
        state.focusSystem("b")
        assertEquals(games, state.gamePage())
        assertNull(state.platformPage().second)
    }

    @Test fun `shared cross turns between wheels not between individual covers and can reverse`() {
        val state = library(LibraryView.Cross)
        val platforms = state.platformPage()
        assertEquals(LibraryView.Cross to null, platforms)
        state.openSystem()
        val games = state.platformPage()
        assertEquals(LibraryView.Cross to "a", games)
        state.focusGame("a", state.games("a")[1].id)
        assertEquals(games, state.platformPage())
        state.back()
        assertEquals(platforms, state.platformPage())
        state.openSystem()
        assertEquals(games, state.platformPage())
        state.stepSystem(1)
        assertEquals(LibraryView.Cross to "b", state.platformPage())
    }

    @Test fun `direction follows displayed art even when focus has already moved again`() {
        val state = library(LibraryView.Cross)
        state.focusSystem("b")
        val platform = checkNotNull(state.stageFocus())
        state.openSystem()
        val first = checkNotNull(state.stageFocus())
        state.focusGame("b", state.games("b")[3].id)
        val fourth = checkNotNull(state.stageFocus())
        state.focusGame("b", state.games("b")[1].id)
        val second = checkNotNull(state.stageFocus())
        assertEquals(1, first.directionFrom(platform))
        assertEquals(1, second.directionFrom(first))
        assertEquals(-1, second.directionFrom(fourth))
        assertEquals(-1, platform.directionFrom(first))
        state.back()
        assertEquals(platform, state.stageFocus())
        assertEquals(state.games("b")[3].title, fourth.title)
    }

    @Test fun `a collection routes its marquee but keeps the game's own platform background`() {
        val state = library(LibraryView.Carousel)
        val entry = checkNotNull(state.entry("a"))
        state.loadGroups(listOf(entry.copy(system = entry.system.copy(id = FAVOURITES_GROUP))))
        state.edit { prefs -> prefs.with(FAVOURITES_GROUP) {
            it.copy(look = it.look.copy(marqueeScreen = MarqueeScreen.Bottom))
        } }
        state.showShelf(FAVOURITES_GROUP)
        val focus = checkNotNull(state.stageFocus())
        assertEquals("a", focus.subject.systemId)
        assertEquals(MarqueeScreen.Bottom, focus.look.destination)
    }

    @Test fun `cross never pairs the next game totals with a logo still leaving`() {
        val next = dev.cordless.loft.data.play.GamePlay(times = 3)
        assertNull(crossStats(next, "b", "a"))
        assertNull(crossStats(next, "b", null))
        assertEquals(next, crossStats(next, "b", "b"))
    }
}