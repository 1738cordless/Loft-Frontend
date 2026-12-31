package dev.cordless.loft.data.library

import dev.cordless.loft.core.storage.StorageProblem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SeveralFoldersTest {
    @get:Rule val temp = TemporaryFolder()

    private val third = "content://test.documents/tree/three"
    private val grants = FakeGrants()
    private val one = FakeTree().files("nes/Alpha.nes", "psx/Beta.chd")
    // A provider names its folders by the disk they are on, so another folder never has the same ids.
    private val two = FakeTree("Card").files("card/nes/Gamma.nes", "card/psx/deep/Delta.chd")
    private val three = FakeTree("Odd").files("odd/My carts/Epsilon.nes", "odd/My carts/note.txt", "odd/Photos/x.jpg", "odd/psx/Zeta.chd")
    private val dir get() = temp.root.resolve("library")
    private val file get() = FileLibraryStore(dir)

    private fun TestScope.library(store: LibraryStore = file) = GameLibrary(
        grants, openTree = { mapOf(TREE to one, OTHER_TREE to two, third to three).getValue(it) }, store, { Systems }, backgroundScope, now = { 5 }, log = {},
    ).also { runCurrent() }

    private val GameLibrary.now get() = state.value
    private val GameLibrary.titles get() = now.index?.games?.map { it.title }
    private fun GameLibrary.game(title: String) = now.index!!.games.first { it.title == title }

    private fun TestScope.with(library: GameLibrary, vararg uris: String) = library.also { uris.forEach { uri -> it.add(uri, 1); runCurrent() } }
    private fun TestScope.both() = library().also { it.choose(TREE, 1); runCurrent(); with(it, OTHER_TREE) }

    @Test fun `a folder that is added joins the others and only it is read`() = runTest {
        val library = library()
        library.choose(TREE, 1)
        runCurrent()
        val alpha = library.game("Alpha")
        one.listed.clear()
        with(library, OTHER_TREE)
        assertEquals(ScanEnd.Finished, library.now.last)
        assertEquals("in catalog order, and by name", listOf("Alpha", "Gamma", "Beta", "Delta"), library.titles)
        assertEquals(listOf("Games", "Card"), library.now.all.map { it.name })
        assertEquals("ids stay, so nothing that hangs on them is lost", alpha.id, library.game("Alpha").id)
        assertTrue(one.listed.isEmpty())
        assertEquals(setOf(TREE, OTHER_TREE), grants.held)
        assertFalse(library.now.adds)
        assertNull(library.now.pending)
    }

    @Test fun `every game is opened through the folder it is in`() = runTest {
        val library = both()
        fun treeOf(title: String) = library.now.index!!.launchReference(library.game(title).id)!!.treeUri
        assertEquals(listOf(TREE, TREE, OTHER_TREE, OTHER_TREE), listOf("Alpha", "Beta", "Gamma", "Delta").map(::treeOf))
    }

    @Test fun `it is all there after a restart, without reading a folder`() = runTest {
        val library = both()
        one.listed.clear()
        two.listed.clear()
        val again = library()
        assertEquals(library.now.index, again.now.index)
        assertEquals(library.now.all, again.now.all)
        assertTrue(one.listed.isEmpty() && two.listed.isEmpty())
        assertNull(again.now.last)
    }

    @Test fun `looking again reads all of them and follows what moved from one to the other`() = runTest {
        two.file("card/nes/Long name.nes", ByteArray(40))
        val library = both()
        val before = library.game("Long name").id
        two.remove("card/nes/Long name.nes")
        one.file("nes/Long name.nes", ByteArray(40))
        one.file("nes/New.nes", ByteArray(3))
        library.refresh()
        runCurrent()
        assertEquals(listOf("Alpha", "Gamma", "Long name", "New", "Beta", "Delta"), library.titles)
        assertEquals(library.game("Long name").id, library.now.index!!.currentId(before))
        assertEquals(TREE, library.now.index!!.launchReference(library.game("Long name").id)!!.treeUri)
    }

    @Test fun `a card that is out keeps its games, and the other folder is still brought up to date`() = runTest {
        val library = both()
        two.failures["root"] = StorageProblem.Missing
        one.files("nes/New.nes")
        library.refresh()
        runCurrent()
        assertEquals(ScanEnd.Finished, library.now.last)
        assertEquals(listOf("Alpha", "Gamma", "New", "Beta", "Delta"), library.titles)
        assertEquals(mapOf(OTHER_TREE to LibraryProblem.FolderMissing), library.now.troubles)
        assertTrue(library.game("Gamma").isUnconfirmed)
        assertFalse(library.game("Alpha").isUnconfirmed)
        assertFalse(library.now.index!!.isFullScan)
        two.failures.clear()
        library.refresh()
        runCurrent()
        assertEquals(emptyMap<String, LibraryProblem>(), library.now.troubles)
        assertFalse(library.game("Gamma").isUnconfirmed)
        assertTrue(library.now.index!!.isFullScan)
    }

    @Test fun `when none of them answers nothing changes`() = runTest {
        val library = both()
        val before = library.now.index
        one.failures["root"] = StorageProblem.Unavailable
        two.failures["root"] = StorageProblem.Missing
        library.refresh()
        runCurrent()
        assertEquals(ScanEnd.Failed(LibraryProblem.FolderUnavailable), library.now.last)
        assertEquals(before, library.now.index)
        assertEquals(setOf(TREE, OTHER_TREE), library.now.troubles.keys)
    }

    @Test fun `lost access to one folder is told about that one, and picking it again puts it right`() = runTest {
        both()
        grants.held -= OTHER_TREE
        val again = library()
        assertNull(again.now.last)
        assertEquals(mapOf(OTHER_TREE to LibraryProblem.AccessLost), again.now.troubles)
        with(again, OTHER_TREE)
        assertEquals(emptyMap<String, LibraryProblem>(), again.now.troubles)
        assertEquals(2, again.now.all.size)
        assertEquals(setOf(TREE, OTHER_TREE), grants.held)
    }

    @Test fun `removing a folder takes its games and its access, and the first one can go too`() = runTest {
        val library = with(both(), third)
        val gamma = library.game("Gamma").id
        library.remove(TREE)
        runCurrent()
        assertEquals(listOf("Gamma", "Delta", "Zeta"), library.titles)
        assertEquals(gamma, library.game("Gamma").id)
        assertEquals(listOf("Card", "Odd"), library.now.all.map { it.name })
        assertEquals(setOf(OTHER_TREE, third), grants.held)
        assertEquals(OTHER_TREE, library.now.index!!.launchReference(gamma)!!.treeUri)
        assertEquals(third, library.now.index!!.launchReference(library.game("Zeta").id)!!.treeUri)
        assertEquals(library.now.index, library().now.index)
        library.remove(third)
        library.remove(OTHER_TREE)
        runCurrent()
        assertEquals("the last one stays", listOf("Card"), library.now.all.map { it.name })
    }

    @Test fun `a file that is in two folders is listed once and outlives the first of them`() = runTest {
        one.files("roms/nes/Same.nes")
        two.files("roms/nes/Same.nes")
        val library = both()
        assertEquals(1, library.titles!!.count { it == "Same" })
        assertEquals(TREE, library.now.index!!.launchReference(library.game("Same").id)!!.treeUri)
        library.remove(TREE)
        runCurrent()
        assertEquals(listOf("Gamma", "Same", "Delta"), library.titles)
        assertEquals(OTHER_TREE, library.now.index!!.launchReference(library.game("Same").id)!!.treeUri)
    }

    @Test fun `adding can be stopped, and the folder then waits or is given up`() = runTest {
        val library = library()
        library.choose(TREE, 1)
        runCurrent()
        two.failures["root"] = StorageProblem.Unavailable
        with(library, OTHER_TREE)
        assertEquals(ScanEnd.Failed(LibraryProblem.FolderUnavailable), library.now.last)
        assertEquals(listOf("Alpha", "Beta"), library.titles)
        two.failures.clear()
        val again = library()
        assertTrue(again.now.adds)
        again.refresh()
        runCurrent()
        assertEquals(4, again.titles?.size)
        three.failures["root"] = StorageProblem.Missing
        with(again, third)
        again.keepCurrentFolder()
        runCurrent()
        assertEquals(setOf(TREE, OTHER_TREE), grants.held)
        assertEquals(2, again.now.all.size)
    }

    @Test fun `picking a folder in the setup replaces one, but never several`() = runTest {
        val library = library()
        library.choose(TREE, 1)
        library.choose(OTHER_TREE, 1)
        runCurrent()
        assertEquals(listOf("Card"), library.now.all.map { it.name })
        with(library, TREE)
        library.choose(third, 1)
        runCurrent()
        assertEquals(listOf("Card", "Games", "Odd"), library.now.all.map { it.name })
    }

    @Test fun `a restart between the two saves ends up with what the index says`() = runTest {
        both()
        val folders = file.loadFolders()!!
        file.saveFolders(LibraryFolders(folders.current, pending = LibraryFolder(OTHER_TREE, ""), adds = true))
        val again = library()
        assertEquals(folders, file.loadFolders())
        assertNull(again.now.pending)
        assertEquals(2, again.now.all.size)
    }

    @Test fun `a save that fails takes nothing away`() = runTest {
        both()
        val real = file
        val library = library(object : LibraryStore by real {
            override fun saveIndex(index: GameIndex) = throw IOException()
        })
        library.remove(TREE)
        runCurrent()
        assertEquals(ScanEnd.Failed(LibraryProblem.SaveFailed), library.now.last)
        assertEquals(4, library.titles?.size)
        assertEquals(setOf(TREE, OTHER_TREE), grants.held)
    }

    @Test fun `folders without a platform are told, and one can be picked for them`() = runTest {
        val library = with(both(), third)
        val other = library.now.index!!.others.first { it.name == "My carts" }
        assertEquals(listOf("My carts", "Photos"), library.now.index!!.others.filter { it.treeUri == third }.map { it.name })
        one.listed.clear()
        library.name(other, "nes")
        runCurrent()
        assertTrue("only its own folder is read", one.listed.isEmpty())
        assertEquals("nes", library.game("Epsilon").systemId)
        assertEquals("the ones beside it are still read", "psx", library.game("Zeta").systemId)
        assertEquals(listOf("Photos"), library.now.index!!.others.filter { it.treeUri == third }.map { it.name })
        assertEquals(listOf("My carts"), library().now.rules.map { it.name })
        library.refresh()
        runCurrent()
        assertTrue("Epsilon" in library.titles!!)
        library.name(other, null)
        runCurrent()
        assertFalse("Epsilon" in library.titles!!)
        assertTrue(library.now.rules.isEmpty())
    }

    @Test fun `picking another platform keeps what belongs to the games`() = runTest {
        three.files("odd/My discs/Eta.chd")
        val library = with(both(), third)
        val discs = library.now.index!!.others.first { it.name == "My discs" }
        library.name(discs, "ps2")
        runCurrent()
        val before = library.game("Eta").id
        library.name(discs, "psx")
        runCurrent()
        assertEquals("psx", library.game("Eta").systemId)
        assertEquals(library.game("Eta").id, library.now.index!!.currentId(before))
    }

    @Test fun `a folder of one platform can be picked by itself`() = runTest {
        val tree = FakeTree("My carts").files("Eta.nes")
        val library = GameLibrary(grants, { tree }, file, { Systems }, backgroundScope, now = { 5 }, log = {})
        library.choose(TREE, 1)
        runCurrent()
        assertEquals(emptyList<String>(), library.titles)
        val top = library.now.index!!.others.single()
        assertEquals("My carts", top.name)
        library.name(top, "nes")
        runCurrent()
        assertEquals(listOf("Eta"), library.titles)
    }

    @Test fun `a platform picked for one folder does not hide systems beside it`() = runTest {
        val tree = FakeTree("Stuff").files("Set A/nes/Alpha.nes", "Set B/Beta.nes")
        val library = GameLibrary(grants, { tree }, file, { Systems }, backgroundScope, now = { 5 }, log = {})
        library.choose(TREE, 1)
        runCurrent()
        assertEquals(listOf("Set B"), library.now.index!!.others.map { it.name })
        library.name(library.now.index!!.others.single(), "nes")
        runCurrent()
        assertEquals(listOf("Alpha", "Beta"), library.titles)
    }

    @Test fun `what an older version saved opens as it is, with nothing to scan`() = runTest {
        val library = library()
        library.choose(TREE, 1)
        runCurrent()
        val index = dir.resolve(FileLibraryStore.INDEX)
        val folders = dir.resolve(FileLibraryStore.FOLDERS)
        // As 0.5.0 wrote them.
        index.writeText(index.readText().replace(",\"more\":[]", "").replace(Regex(",\"others\":\\[[^]]*]"), "").replace(",\"treeUri\":null", ""))
        folders.writeText("""{"current":{"treeUri":"$TREE","name":"Games"},"pending":null}""")
        one.listed.clear()
        val again = library()
        assertEquals(library.now.index!!.games, again.now.index!!.games)
        assertEquals(listOf(LibraryFolder(TREE, "Games")), again.now.all)
        assertNull(again.now.last)
        assertTrue(one.listed.isEmpty())
        with(again, OTHER_TREE)
        assertEquals(4, again.titles?.size)
    }

    @Test fun `the progress of several folders is one bar that never goes back`() = runTest {
        val seen = mutableListOf<Float>()
        val library = both()
        two.beforeList = { library.now.scan?.share?.let(seen::add) }
        one.beforeList = two.beforeList
        library.refresh()
        runCurrent()
        assertEquals(seen.sorted(), seen)
        assertTrue(seen.any { it >= 0.5f })
        assertTrue(seen.all { it in 0f..1f })
    }
}
