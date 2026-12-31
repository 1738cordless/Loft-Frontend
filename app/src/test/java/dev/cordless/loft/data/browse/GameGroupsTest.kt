package dev.cordless.loft.data.browse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameGroupsTest {
    private val games = listOf(game("a"), game("b", system = "nes"), game("c"))

    @Test
    fun `shelves without games are left out`() {
        assertEquals(emptyList<GameGroup>(), groupsOf(games, GameFacts()))
    }

    @Test
    fun `favourites come before the player's own collections`() {
        val (made, result) = LibraryMarks(favourites = setOf("b")).create("Couch")
        val id = (result as CollectionResult.Done).id
        val groups = groupsOf(games, GameFacts(marks = made.withGames(id, listOf("c", "a"))))
        assertEquals(listOf(FAVOURITES_GROUP, groupOf(id)), groups.map { it.id })
        assertEquals(listOf("b"), groups[0].games.ids())
        assertEquals(listOf("c", "a"), groups[1].games.ids())
        assertEquals("Couch", groups[1].name)
    }

    @Test
    fun `an empty collection waits until it has a game`() {
        val (made, _) = LibraryMarks().create("Later")
        assertEquals(emptyList<GameGroup>(), groupsOf(games, GameFacts(marks = made)))
    }

    @Test
    fun `only the player's own shelves lead back to a collection`() {
        assertEquals("3", collectionOf(groupOf("3")))
        assertNull(collectionOf(FAVOURITES_GROUP))
        assertNull(collectionOf(RECENT_GROUP))
        assertNull(collectionOf("psx"))
        assertTrue(isGroup(RECENT_GROUP))
        assertFalse(isGroup("psx"))
    }
}
