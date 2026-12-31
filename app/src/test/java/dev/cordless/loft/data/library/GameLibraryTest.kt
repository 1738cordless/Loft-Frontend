package dev.cordless.loft.data.library

import dev.cordless.loft.core.storage.GrantResult
import dev.cordless.loft.core.storage.StorageProblem
import dev.cordless.loft.data.catalog.SystemDef
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class GameLibraryTest {
    @get:Rule val temp = TemporaryFolder()

    private val grants = FakeGrants()
    private val one = FakeTree().files("nes/Alpha.nes", "psx/Beta.chd")
    private val two = FakeTree("More").files("nes/Gamma.nes")
    private var catalog = Systems
    private val dir: File get() = temp.root.resolve("library")

    private fun TestScope.library(store: LibraryStore = FileLibraryStore(dir), systems: suspend () -> List<SystemDef> = { catalog }) = GameLibrary(
        grants, openTree = { if (it == TREE) one else two }, store, systems, backgroundScope, now = { 5 }, log = {},
    ).also { runCurrent() }

    private val GameLibrary.now get() = state.value
    private val GameLibrary.titles get() = now.index?.games?.map { it.title }?.sorted()

    private fun TestScope.chosen(uri: String = TREE) = library().also { it.choose(uri, 1); runCurrent() }

    @Test fun `it starts with nothing`() = runTest {
        val library = library()
        assertEquals(GameLibraryState(isLoaded = true), library.now)
        library.refresh()
        runCurrent()
        assertEquals(ScanEnd.Failed(LibraryProblem.NoFolder), library.now.last)
    }

    @Test fun `choosing a folder scans it and the result is there after a restart`() = runTest {
        val library = chosen()
        assertEquals(ScanEnd.Finished, library.now.last)
        assertNull(library.now.scan)
        assertEquals(LibraryFolder(TREE, "Games"), library.now.folder)
        assertNull(library.now.pending)

        one.listed.clear()
        val again = library()
        assertEquals(library.now.index, again.now.index)
        assertEquals(library.now.folder, again.now.folder)
        assertTrue("starting up reads no folders", one.listed.isEmpty())
    }

    @Test fun `after an update that knows more systems it scans again by itself, once`() = runTest {
        catalog = Systems.filter { it.id != "psx" }
        assertEquals(listOf("Alpha"), chosen().titles)
        catalog = Systems
        assertEquals(listOf("Alpha", "Beta"), library().titles)
        one.listed.clear()
        library()
        assertTrue("the second start reads no folders", one.listed.isEmpty())
    }

    @Test fun `without access an update leaves the saved games alone`() = runTest {
        catalog = Systems.filter { it.id != "psx" }
        chosen()
        catalog = Systems
        grants.held.clear()
        val again = library()
        assertEquals(listOf("Alpha"), again.titles)
        assertEquals(ScanEnd.Failed(LibraryProblem.AccessLost), again.now.last)
    }

    @Test fun `without lasting read access nothing changes`() = runTest {
        val library = chosen()
        mapOf(
            GrantResult.NoReadAccess to LibraryProblem.NoReadAccess,
            GrantResult.NotKept to LibraryProblem.AccessNotKept,
            GrantResult.NotAFolder to LibraryProblem.NotAFolder,
        ).forEach { (answer, problem) ->
            grants.answer = answer
            library.choose(OTHER_TREE, 0)
            runCurrent()
            assertEquals(ScanEnd.Failed(problem), library.now.last)
            assertEquals(TREE, library.now.folder?.treeUri)
            assertNull(library.now.pending)
            assertEquals(listOf("Alpha", "Beta"), library.titles)
        }
    }

    @Test fun `lost access keeps the last good index, now and after a restart`() = runTest {
        val library = chosen()
        grants.held.clear()
        library.refresh()
        runCurrent()
        assertEquals(ScanEnd.Failed(LibraryProblem.AccessLost), library.now.last)
        assertEquals(listOf("Alpha", "Beta"), library.titles)

        val again = library()
        assertEquals(ScanEnd.Failed(LibraryProblem.AccessLost), again.now.last)
        assertEquals(listOf("Alpha", "Beta"), again.titles)
    }

    @Test fun `a folder that is gone, broken or taken away halfway keeps the last good index`() = runTest {
        val library = chosen()
        mapOf(
            StorageProblem.Missing to LibraryProblem.FolderMissing,
            StorageProblem.Unavailable to LibraryProblem.FolderUnavailable,
            StorageProblem.AccessLost to LibraryProblem.AccessLost,
        ).forEach { (storage, problem) ->
            one.failures["root"] = storage
            library.refresh()
            runCurrent()
            assertEquals(ScanEnd.Failed(problem), library.now.last)
            assertEquals(listOf("Alpha", "Beta"), library.titles)
        }
        assertEquals(listOf("Alpha", "Beta"), library().titles)
    }

    @Test fun `a folder that is really empty now replaces the old index`() = runTest {
        val library = chosen()
        one.remove("nes/Alpha.nes").remove("psx/Beta.chd")
        library.refresh()
        runCurrent()
        assertEquals(ScanEnd.Finished, library.now.last)
        assertEquals(emptyList<String>(), library.titles)
    }

    @Test fun `cancelling stops the reading and keeps the last good index`() = runTest {
        val library = chosen()
        one.files("nes/New.nes")
        one.listed.clear()
        one.beforeList = { if (it != "root") awaitCancellation() }
        library.refresh()
        runCurrent()
        assertNotNull(library.now.scan)
        library.cancel()
        runCurrent()
        assertNull(library.now.scan)
        assertEquals(ScanEnd.Cancelled, library.now.last)
        assertEquals(listOf("Alpha", "Beta"), library.titles)
        assertEquals(listOf("root"), one.listed)

        one.beforeList = {}
        library.refresh()
        runCurrent()
        assertEquals(listOf("Alpha", "Beta", "New"), library.titles)
    }

    @Test fun `refresh during a scan does not start a second one`() = runTest {
        val gate = CompletableDeferred<Unit>()
        one.beforeList = { gate.await() }
        val library = chosen()
        repeat(3) { library.refresh() }
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertEquals(1, one.listed.count { it == "root" })
        assertEquals(ScanEnd.Finished, library.now.last)
    }

    @Test fun `a new folder takes over only when its own scan is done, and then the old access is given back`() = runTest {
        val library = chosen()
        val gate = CompletableDeferred<Unit>()
        two.beforeList = { gate.await() }
        library.choose(OTHER_TREE, 1)
        runCurrent()
        assertEquals(TREE, library.now.folder?.treeUri)
        assertEquals(OTHER_TREE, library.now.pending?.treeUri)
        assertEquals(listOf("Alpha", "Beta"), library.titles)
        assertEquals(setOf(TREE, OTHER_TREE), grants.held)

        gate.complete(Unit)
        runCurrent()
        assertEquals(LibraryFolder(OTHER_TREE, "More"), library.now.folder)
        assertNull(library.now.pending)
        assertEquals(listOf("Gamma"), library.titles)
        assertEquals(setOf(OTHER_TREE), grants.held)
    }

    @Test fun `a new folder that fails can be tried again, even after a restart, or dropped`() = runTest {
        chosen()
        two.failures["root"] = StorageProblem.Unavailable
        chosen(OTHER_TREE)
        val library = library()
        assertEquals(TREE, library.now.folder?.treeUri)
        assertEquals(OTHER_TREE, library.now.pending?.treeUri)
        assertEquals(listOf("Alpha", "Beta"), library.titles)

        library.keepCurrentFolder()
        runCurrent()
        assertNull(library.now.pending)
        assertEquals(setOf(TREE), grants.held)
        library.refresh()
        runCurrent()
        assertEquals(listOf("Alpha", "Beta"), library.titles)
        assertNull(library().now.pending)
    }

    @Test fun `trying the new folder again finishes the change`() = runTest {
        chosen()
        two.failures["root"] = StorageProblem.Unavailable
        val library = chosen(OTHER_TREE)
        two.failures.clear()
        library.refresh()
        runCurrent()
        assertEquals(listOf("Gamma"), library.titles)
        assertEquals(setOf(OTHER_TREE), grants.held)
    }

    @Test fun `choosing the same folder again keeps its access`() = runTest {
        val library = chosen()
        library.choose(TREE, 1)
        runCurrent()
        assertEquals(setOf(TREE), grants.held)
        assertEquals(ScanEnd.Finished, library.now.last)
    }

    @Test fun `picking a third folder during a scan gives up the second`() = runTest {
        val third = "content://test.documents/tree/three"
        val library = chosen()
        two.beforeList = { awaitCancellation() }
        library.choose(OTHER_TREE, 1)
        runCurrent()
        two.beforeList = {}
        library.choose(third, 1)
        runCurrent()
        assertEquals(setOf(third), grants.held)
        assertEquals(third, library.now.folder?.treeUri)
    }

    @Test fun `a save that fails keeps the last good index in memory and on disk`() = runTest {
        val files = FileLibraryStore(dir)
        val broken = object : LibraryStore by files {
            override fun saveIndex(index: GameIndex): Unit = throw IOException("disk full")
        }
        chosen()
        one.files("nes/New.nes")
        val library = library(broken)
        library.refresh()
        runCurrent()
        assertEquals(ScanEnd.Failed(LibraryProblem.SaveFailed), library.now.last)
        assertEquals(listOf("Alpha", "Beta"), library.titles)
        assertEquals(listOf("Alpha", "Beta"), library().titles)
    }

    @Test fun `without a usable catalog nothing is replaced`() = runTest {
        val library = chosen()
        catalog = emptyList()
        library.refresh()
        runCurrent()
        assertEquals(ScanEnd.Failed(LibraryProblem.NoSystems), library.now.last)
        assertEquals(listOf("Alpha", "Beta"), library.titles)
    }

    @Test fun `a damaged index is reported, and the folder is still known`() = runTest {
        chosen()
        dir.resolve(FileLibraryStore.INDEX).writeText("{ half a fi")
        val library = library()
        assertEquals(ScanEnd.Failed(LibraryProblem.SavedIndexUnreadable), library.now.last)
        assertEquals(TREE, library.now.folder?.treeUri)
        library.refresh()
        runCurrent()
        assertEquals(listOf("Alpha", "Beta"), library.titles)
    }

    @Test fun `a damaged note about the folder is put right from the index`() = runTest {
        chosen()
        dir.resolve(FileLibraryStore.FOLDERS).writeText("")
        val library = library()
        assertEquals(LibraryFolder(TREE, "Games"), library.now.folder)
        assertNull(library.now.last)
        assertEquals(LibraryFolders(LibraryFolder(TREE, "Games")), FileLibraryStore(dir).loadFolders())
    }

    @Test fun `an index from another version, or one that contradicts itself, is not used`() = runTest {
        chosen()
        val file = dir.resolve(FileLibraryStore.INDEX)
        val good = file.readText()
        listOf("\"schemaVersion\":1" to "\"schemaVersion\":99", "\"folder\":1" to "\"folder\":77").forEach { (from, to) ->
            assertTrue(from in good)
            file.writeText(good.replace(from, to))
            assertEquals(ScanEnd.Failed(LibraryProblem.SavedIndexUnreadable), library().now.last)
        }
    }

    @Test fun `a cancel right after choosing keeps the choice`() = runTest {
        val library = library()
        library.choose(TREE, 1)
        library.cancel()
        runCurrent()
        assertNull(library.now.scan)
        assertEquals(TREE, library.now.pending?.treeUri)
        assertNull(library.now.index)
        library.refresh()
        runCurrent()
        assertEquals(listOf("Alpha", "Beta"), library.titles)
    }

    @Test fun `a restart between the two saves finishes the change of folder`() = runTest {
        chosen()
        val before = dir.resolve(FileLibraryStore.FOLDERS)
        before.writeText(before.readText().replace("\"pending\":null", "\"pending\":{\"treeUri\":\"$OTHER_TREE\",\"name\":\"\"}"))
        val halfway = before.readText()
        chosen(OTHER_TREE)
        before.writeText(halfway)
        grants.held += TREE
        val library = library()
        assertEquals(OTHER_TREE, library.now.folder?.treeUri)
        assertNull(library.now.pending)
        assertEquals(listOf("Gamma"), library.titles)
        assertEquals(setOf(OTHER_TREE), grants.held)
    }

    @Test fun `a renamed file is followed, also after a restart`() = runTest {
        one.file("psx/Old Name.chd", ByteArray(3) { 1 })
        val library = chosen()
        val before = library.now.index!!.games.single { it.title == "Old Name" }.id
        one.remove("psx/Old Name.chd").file("psx/Name New.chd", ByteArray(3) { 1 })
        library.refresh()
        runCurrent()
        val index = library.now.index!!
        val after = index.games.single { it.title == "Name New" }.id
        assertEquals(mapOf(before to after), index.moves)
        assertEquals(after, library().now.index?.currentId(before))
        library.refresh()
        runCurrent()
        assertEquals(emptyMap<String, String>(), library.now.index?.moves)
    }

    @Test fun `nothing personal reaches the log`() = runTest {
        val lines = mutableListOf<String>()
        one.failures["psx"] = StorageProblem.Unavailable
        val library = GameLibrary(grants, { one }, FileLibraryStore(dir), { catalog }, backgroundScope, { 5 }, lines::add)
        library.choose(TREE, 1)
        runCurrent()
        assertTrue(lines.isNotEmpty())
        val private = listOf("content:", "Alpha", "Beta", "Games", "nes/", "psx", TREE)
        assertTrue(lines.toString(), lines.none { line -> private.any { it in line } })
    }

    @Test fun `an index of an older version opens, without what nobody can put right`() = runTest {
        chosen()
        val file = dir.resolve(FileLibraryStore.INDEX)
        val saved = file.readText()
        assertTrue("\"unknownFolders\":[]" in saved && "\"issues\":[]" in saved)
        file.writeText(
            saved.replace("\"unknownFolders\":[]", "\"unknownFolders\":[{\"documentId\":\"x\",\"name\":\"Holiday\",\"files\":2}]").replace(
                "\"issues\":[],\"issueCount\":0",
                "\"issues\":[{\"kind\":\"FolderTooDeep\",\"name\":\"a\"},{\"kind\":\"PartMissing\",\"name\":\"b\"}],\"issueCount\":2",
            ),
        )
        val library = library()
        assertEquals(listOf("Alpha", "Beta"), library.titles)
        assertEquals(listOf(ScanIssue(IssueKind.PartMissing, "b")), library.now.index?.issues)
        assertEquals(1, library.now.index?.issueCount)
        assertEquals(emptyList<UnknownFolder>(), library.now.index?.unknownFolders)
    }
}
