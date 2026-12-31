package dev.cordless.loft.data.library

import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.data.catalog.SystemDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AppGamesTest {
    private val systems = listOf("psx", "epic", "androidgames", "arcade").map { SystemDef(it, it, it, listOf(it), listOf("app"), 1f) }
    private fun app(name: String, system: String = "androidgames") = AppGame(system, AppRef("test.${name.lowercase()}", "Main", name))
    private fun file(id: String, system: String) = LibraryGame(id, system, id, GameFile("doc/$id", "$id.app", 0, 1, 1))
    private fun index(vararg games: LibraryGame) =
        GameIndex(1, "content://tree", "Games", 5, true, listOf(IndexedFolder("root", "Games", null)), games.toList(), emptyList(), emptyList(), 0, mapOf("old" to "a"))

    @Test
    fun `apps join the scanned games in the usual order`() {
        val scanned = index(file("a", "psx"), file("m", "androidgames"), file("z", "arcade"))
        val all = withApps(scanned, systems, listOf(app("Zebra"), app("Beta"), app("Box", "epic")))!!
        assertEquals(listOf("a", "Box", "Beta", "m", "Zebra", "z"), all.games.map { it.title })
        assertEquals(mapOf("psx" to 1, "epic" to 1, "androidgames" to 3, "arcade" to 1), all.counts)
        assertEquals("what the scan knew stays", scanned.copy(games = emptyList()), all.copy(games = emptyList()))
        assertSame(scanned, withApps(scanned, systems, emptyList()))
    }

    @Test
    fun `without a folder there are only apps, and without both nothing`() {
        assertEquals(listOf("Beta"), withApps(null, systems, listOf(app("Beta")))!!.games.map { it.title })
        assertNull(withApps(null, systems, emptyList()))
    }

    @Test
    fun `a file that opens the same app takes its place`() {
        val named = listOf(app("Beta").ref.copy(label = "Another name"))
        assertEquals(listOf("m"), withApps(index(file("m", "androidgames")), systems, listOf(app("Beta")), named)!!.games.map { it.title })
    }

    @Test
    fun `an id lasts as long as the app, and is never one of a file`() {
        assertEquals(app("Beta").id, app("Beta").copy(ref = app("Beta").ref.copy(label = "Renamed")).id)
        assertEquals(4, setOf(app("Beta").id, app("Beta", "epic").id, app("Gamma").id, app("Beta").copy(ref = AppRef("test.beta", "Other", "Beta")).id).size)
        assertTrue(isInstalledAppId(app("Beta").id))
        val ofFile = gameId("com.android.externalstorage.documents", "test.beta/Main", "androidgames")
        assertFalse(isInstalledAppId(ofFile))
        assertNotEquals(ofFile, app("Beta").id.removePrefix("app-"))
        assertTrue("a name the art folders take", app("Beta").id.all { it in 'a'..'z' || it in '0'..'9' || it == '-' })
    }

    @Test
    fun `hidden games leave their platform, and a platform of hidden games leaves the shelf`() {
        val all = withApps(index(file("a", "psx"), file("b", "psx")), systems, listOf(app("Beta")))!!
        val left = all.entriesFor(systems, setOf("a", app("Beta").id))
        assertEquals(listOf("psx" to listOf("b")), left.map { entry -> entry.system.id to entry.games.map { it.id } })
    }
}
