package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.core.settings.LoftJson
import dev.cordless.loft.data.browse.FAVOURITES_GROUP
import dev.cordless.loft.data.browse.RECENT_GROUP
import dev.cordless.loft.data.catalog.SampleLibrary
import dev.cordless.loft.data.catalog.SystemDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformVisibilityTest {
    private val entries = SampleLibrary { "Game $it" }.entriesFor(listOf("c", "a", "b").map {
        SystemDef(it, it, it, listOf(it), listOf(it), 1f)
    })
    private var saved = LoftJson.decodeFromString(LibraryPrefs.serializer(), "{}")
    private fun library() = LibraryState({ 0L }, { saved = it(saved) }).apply { load(entries, saved) }

    @Test fun `recent can be hidden and restored without hiding favourites or losing entries`() {
        val groups = listOf(RECENT_GROUP, FAVOURITES_GROUP).map { id ->
            entries.first().let { it.copy(system = it.system.copy(id = id)) }
        }
        library().apply { loadGroups(groups); hidePlatform(RECENT_GROUP) }
        val state = library().apply { loadGroups(groups) }
        assertEquals(groups.drop(1) + entries, state.systems)
        assertEquals(groups.take(1), state.hiddenPlatforms)
        state.restorePlatform(RECENT_GROUP)
        assertEquals(groups + entries, state.systems)
    }

    @Test fun `all hidden survives restart and Start can restore in the original order`() {
        val state = library()
        assertTrue(saved.hiddenPlatforms.isEmpty())
        entries.forEach { state.hidePlatform(it.system.id) }
        saved = LoftJson.decodeFromString(LibraryPrefs.serializer(), LoftJson.encodeToString(LibraryPrefs.serializer(), saved))
        val restarted = library()
        assertNull(restarted.system)
        assertEquals(CollectionScope.Platforms, restarted.collectionScope)
        assertEquals(entries, restarted.hiddenPlatforms)
        restarted.restorePlatform("b")
        assertEquals("b", restarted.system?.system?.id)
        restarted.restorePlatform("c")
        restarted.restorePlatform("a")
        assertEquals(entries, restarted.platforms)
        assertTrue(saved.hiddenPlatforms.isEmpty())
    }

    @Test fun `custom moves skip hidden slots and leave games and collections intact`() {
        val state = library()
        val group = entries.first().let { it.copy(system = it.system.copy(id = FAVOURITES_GROUP)) }
        state.loadGroups(listOf(group))
        state.hidePlatform(FAVOURITES_GROUP)
        state.focusSystem("a")
        state.hidePlatform("a")
        assertEquals("b", state.system?.system?.id)
        assertEquals(group, state.systems.first())
        assertEquals(entries[1], state.entry("a"))
        state.choosePlatformSort(null)
        state.movePlatform("b", 0)
        assertEquals(listOf("b", "a", "c"), saved.platformOrder)
        state.restorePlatform("a")
        assertEquals(saved.platformOrder, state.platforms.map { it.system.id })
    }

    @Test fun `a collection arriving after the last hide can still open`() {
        val state = library()
        entries.forEach { state.hidePlatform(it.system.id) }
        val group = entries.first().let { it.copy(system = it.system.copy(id = FAVOURITES_GROUP)) }
        state.loadGroups(listOf(group))
        state.openSystem()
        assertEquals(FAVOURITES_GROUP, state.openSystemId)
    }

    @Test fun `Home shortcuts open hidden shelves without permanently restoring them`() {
        val state = library()
        entries.forEach { state.hidePlatform(it.system.id) }
        state.showShelf("a")
        assertEquals(entries[1], state.system)
        state.back()
        assertNull(state.system)
        val game = entries.first().games.first()
        state.enterGame("c", game.id)
        assertEquals(game, state.game)
        state.back()
        assertNull(state.system)
        assertEquals(entries, state.hiddenPlatforms)
    }
}