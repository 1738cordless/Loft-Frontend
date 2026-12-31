package dev.cordless.loft.data.library

import dev.cordless.loft.core.storage.StorageException
import dev.cordless.loft.core.storage.StorageProblem
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LibraryScannerTest {
    private suspend fun scan(
        tree: FakeTree,
        previous: GameIndex? = null,
        limits: ScanLimits = ScanLimits(),
        onProgress: (ScanProgress) -> Unit = {},
    ) = LibraryScanner(Systems, limits).scan(tree, TREE, previous, at = 1, onProgress)

    private fun GameIndex.titles(system: String) = gamesOf(system).map { it.title }
    private fun GameIndex.kinds() = issues.map { it.kind }

    // Folders and files

    @Test fun `folders match systems by every alias, whatever the case`() = runTest {
        val index = scan(FakeTree().files("NES/Alpha.nes", "Famicom/Beta.NES", "PsX/Gamma.ChD"))
        assertEquals(listOf("Alpha", "Beta"), index.titles("nes"))
        assertEquals(listOf("Gamma"), index.titles("psx"))
        assertEquals(mapOf("nes" to 2, "psx" to 1), index.counts)
        assertEquals(3, index.games.size)
    }

    @Test fun `only the extensions of that system count`() = runTest {
        val index = scan(FakeTree().files("nes/Alpha.nes", "nes/readme.txt", "nes/Beta.chd", "nes/noextension", "nes/.hidden.nes", "nes/._Alpha.nes"))
        assertEquals(listOf("Alpha"), index.titles("nes"))
    }

    @Test fun `games in nested folders belong to the system above them`() = runTest {
        val index = scan(FakeTree().files("nes/A-M/Alpha.nes", "nes/N-Z/deep/er/Omega.nes", "nes/psx/Odd.nes"))
        assertEquals(listOf("Alpha", "Odd", "Omega"), index.titles("nes"))
        assertTrue(index.titles("psx").isEmpty())
    }

    @Test fun `a system folder may itself be the chosen folder, or sit under another folder`() = runTest {
        assertEquals(listOf("Alpha"), scan(FakeTree(rootName = "PSX").files("Alpha.chd")).titles("psx"))
        val nested = scan(FakeTree().files("roms/psx/Alpha.chd"))
        assertEquals(listOf("Alpha"), nested.titles("psx"))
        assertTrue(nested.unknownFolders.isEmpty())
    }

    @Test fun `folders that match nothing are not looked into and not told`() = runTest {
        val tree = FakeTree().files("psx/Alpha.chd", "Holiday/one.jpg", "Holiday/more/three.jpg", "Holiday/nes/Hidden.nes", ".trash/x.nes")
        val index = scan(tree)
        assertTrue(index.unknownFolders.isEmpty())
        assertEquals(0, index.issueCount)
        assertEquals(listOf("root", "psx"), tree.listed)
    }

    @Test fun `international names survive untouched and are in a natural order`() = runTest {
        val names = listOf("Été 10", "Été 2", "日本のゲーム", "Ünïcode ß", "игра", "🎮 pad")
        val index = scan(FakeTree().files(*names.map { "nes/$it.nes" }.toTypedArray()))
        assertEquals(names.toSet(), index.titles("nes").toSet())
        assertTrue(index.titles("nes").indexOf("Été 2") < index.titles("nes").indexOf("Été 10"))
    }

    @Test fun `an empty folder is a finished scan with nothing in it`() = runTest {
        val index = scan(FakeTree())
        assertTrue(index.games.isEmpty())
        assertTrue(index.issues.isEmpty())
    }

    // Identity

    @Test fun `ids stay the same between scans and do not depend on order or neighbours`() = runTest {
        val first = scan(FakeTree().files("nes/Alpha.nes", "nes/Beta.nes"))
        val second = scan(FakeTree().files("nes/New.nes", "nes/Beta.nes", "nes/Alpha.nes"))
        val before = first.games.associate { it.title to it.id }
        val after = second.games.associate { it.title to it.id }
        assertEquals(before["Alpha"], after["Alpha"])
        assertEquals(before["Beta"], after["Beta"])
    }

    @Test fun `two games with the same title keep their own ids`() = runTest {
        val index = scan(FakeTree().files("nes/a/Alpha.nes", "nes/b/Alpha.nes", "nes/Alpha.zip"))
        assertEquals(listOf("Alpha", "Alpha", "Alpha"), index.titles("nes"))
        assertEquals(3, index.games.map { it.id }.toSet().size)
    }

    @Test fun `an id depends on the provider, the document and the system, and gives none of them away`() {
        val id = gameId("provider", "primary:Games/nes/Alpha.nes", "nes")
        assertEquals(id, gameId("provider", "primary:Games/nes/Alpha.nes", "nes"))
        assertNotEquals(id, gameId("other", "primary:Games/nes/Alpha.nes", "nes"))
        assertNotEquals(id, gameId("provider", "primary:Games/nes/Alpha.nes", "psx"))
        assertNotEquals(gameId("a", "bc", "d"), gameId("ab", "c", "d"))
        assertTrue(Regex("[0-9a-f]{32}").matches(id))
    }

    @Test fun `a document that is listed twice is one game`() = runTest {
        val tree = FakeTree().file("nes/Alpha.nes", ByteArray(0), id = "same").file("nes/Alpha copy.nes", ByteArray(0), id = "same")
        assertEquals(1, scan(tree).games.size)
    }

    // CUE and M3U

    @Test fun `the tracks of a cue sheet belong to it`() = runTest {
        val tree = FakeTree().files("megacd/Alpha (Track 1).bin", "megacd/Alpha (Track 2).bin", "megacd/Loose.bin")
            .text("megacd/Alpha.cue", "FILE \"Alpha (Track 1).bin\" BINARY\n  TRACK 01 MODE1/2352\nFILE \"ALPHA (track 2).BIN\" BINARY\n")
        val index = scan(tree)
        assertEquals(listOf("Alpha", "Loose"), index.titles("megacd"))
        val game = index.gamesOf("megacd").first()
        assertEquals(listOf("Alpha (Track 1).bin", "Alpha (Track 2).bin"), game.parts.map { it.name })
        assertTrue(game.isComplete)
    }

    @Test fun `a playlist gathers its discs and their tracks into one game`() = runTest {
        val tree = FakeTree().files("psx/Alpha/1.bin", "psx/Alpha/2.bin", "psx/Other.chd")
            .text("psx/Alpha/1.cue", "FILE 1.bin BINARY")
            .text("psx/Alpha/2.cue", "FILE 2.bin BINARY")
            .text("psx/Alpha.m3u", "\uFEFF# discs\r\n\r\nAlpha\\1.cue\r\n./Alpha/2.cue\r\n")
        val index = scan(tree)
        assertEquals(listOf("Alpha", "Other"), index.titles("psx"))
        assertEquals(listOf("1.cue", "1.bin", "2.cue", "2.bin"), index.gamesOf("psx").first().parts.map { it.name })
        assertTrue(index.issues.isEmpty())
    }

    @Test fun `accents written in either way still find their file`() = runTest {
        val tree = FakeTree().files("psx/Caf\u00e9.chd").text("psx/Set.m3u", "Cafe\u0301.chd")
        assertEquals(listOf("Set"), scan(tree).titles("psx"))
    }

    @Test fun `a playlist can never lead outside the system's folder`() = runTest {
        val tree = FakeTree().files("psx/In.chd", "nes/Out.nes").text(
            "psx/Set.m3u",
            listOf(
                "In.chd", "../nes/Out.nes", "../../../etc/hosts", "/storage/emulated/0/x.chd", "C:\\x.chd", "\\\\nas\\x.chd",
                "content://other/x", "file:///x.chd", "https://example.com/x.chd",
            ).joinToString("\n"),
        )
        val index = scan(tree)
        val set = index.gamesOf("psx").single()
        assertEquals(listOf("In.chd"), set.parts.map { it.name })
        assertEquals(8, set.missingParts)
        assertEquals(listOf("Out"), index.titles("nes"))
        assertEquals(setOf(IssueKind.PartOutsideFolder), index.kinds().toSet())
        assertTrue("only listed documents are ever opened", tree.read == listOf("psx/Set.m3u"))
    }

    @Test fun `going up inside the system's folder is fine`() = runTest {
        val tree = FakeTree().files("psx/discs/1.chd").text("psx/lists/Set.m3u", "../discs/1.chd")
        assertEquals(listOf("Set"), scan(tree).titles("psx"))
    }

    @Test fun `a missing disc is counted and the discs that are there stay together`() = runTest {
        val tree = FakeTree().files("psx/1.chd").text("psx/Set.m3u", "1.chd\n2.chd")
        val index = scan(tree)
        val game = index.gamesOf("psx").single()
        assertEquals(1, game.missingParts)
        assertFalse(game.isComplete)
        assertEquals(listOf(IssueKind.PartMissing), index.kinds())
    }

    @Test fun `a list with nothing behind it is reported, not shown as a game, and an empty one is passed over`() = runTest {
        val tree = FakeTree().files("psx/Real.chd").text("psx/Gone.m3u", "a.chd\nb.chd").text("psx/Blank.m3u", "# nothing\n").text("psx/Gone.cue", "FILE x.bin BINARY")
            .text("psx/Odd.cue", "TITLE \"No files\"").text("psx/Nothing.cue", "")
        val index = scan(tree)
        assertEquals(listOf("Real"), index.titles("psx"))
        assertEquals(setOf(ScanIssue(IssueKind.PartMissing, "Gone.cue", "psx"), ScanIssue(IssueKind.PartMissing, "Gone.m3u", "psx"), ScanIssue(IssueKind.PlaylistEmpty, "Odd.cue", "psx")), index.issues.toSet())
        assertEquals("one thing to put right, however many discs are gone", 3, index.issueCount)
    }

    @Test fun `playlists inside playlists are refused, so they cannot go round in circles`() = runTest {
        val tree = FakeTree().files("psx/1.chd").text("psx/A.m3u", "B.m3u\n1.chd").text("psx/B.m3u", "A.m3u\nB.m3u\n1.chd")
        val index = scan(tree)
        assertEquals(listOf("A", "B"), index.titles("psx"))
        assertTrue(index.kinds().all { it == IssueKind.PlaylistNested })
    }

    @Test fun `a playlist that cannot be read keeps its game and says so`() = runTest {
        val tree = FakeTree().files("psx/1.chd").text("psx/Set.m3u", "1.chd").file("psx/Junk.cue", byteArrayOf(0, 1, 2, 0))
        tree.failures["psx/Set.m3u"] = StorageProblem.Unavailable
        val index = scan(tree)
        assertEquals(listOf("1", "Junk", "Set"), index.titles("psx"))
        assertFalse(index.gamesOf("psx").last().isComplete)
        assertEquals(2, index.kinds().count { it == IssueKind.PlaylistUnreadable })
    }

    @Test fun `a playlist that is far too large is not read into memory`() = runTest {
        val tree = FakeTree().text("psx/Huge.m3u", "x".repeat(200))
        assertEquals(listOf(IssueKind.PlaylistUnreadable), scan(tree, limits = ScanLimits(playlistBytes = 100)).kinds())
    }

    // Trouble

    @Test fun `a folder that cannot be opened does not stop the others`() = runTest {
        val tree = FakeTree().files("nes/Alpha.nes", "psx/locked/Beta.chd", "psx/Gamma.chd")
        tree.failures["psx/locked"] = StorageProblem.AccessLost
        val index = scan(tree)
        assertEquals(2, index.games.size)
        assertEquals(ScanIssue(IssueKind.FolderUnreadable, "locked", "psx"), index.issues.single())
        assertFalse(index.isFullScan)
    }

    @Test fun `games in a folder that cannot be opened this time are kept from last time`() = runTest {
        val tree = FakeTree().files("psx/a/Alpha.chd", "psx/b/Beta.chd", "psx/b/Gone.chd", "nes/Alpha.nes")
        val first = scan(tree)
        tree.failures["psx/a"] = StorageProblem.Unavailable
        tree.remove("psx/b/Gone.chd")
        val second = scan(tree, first)
        assertEquals(listOf("Alpha", "Beta"), second.titles("psx"))
        val kept = second.gamesOf("psx").first()
        assertTrue(kept.isUnconfirmed)
        assertEquals(first.gamesOf("psx").first().id, kept.id)
        assertFalse(second.gamesOf("psx").last().isUnconfirmed)

        // Still kept after a second bad scan, and confirmed again once the folder opens.
        assertTrue(scan(tree, second).gamesOf("psx").first().isUnconfirmed)
        tree.failures.clear()
        assertFalse(scan(tree, second).gamesOf("psx").first().isUnconfirmed)
    }

    @Test fun `a set stays whole when only the folder with its discs cannot be opened`() = runTest {
        val tree = FakeTree().files("psx/discs/1.chd", "psx/2.chd").text("psx/Set.m3u", "discs/1.chd\n2.chd").text("psx/Far.m3u", "discs/1.chd")
        val first = scan(tree)
        tree.failures["psx/discs"] = StorageProblem.Unavailable
        val second = scan(tree, first)
        assertEquals(listOf("Far", "Set"), second.titles("psx"))
        assertEquals(2, second.gamesOf("psx").last().parts.size)

        tree.remove("psx/Far.m3u")
        assertEquals("a playlist that was deleted does not come back", listOf("Set"), scan(tree, first).titles("psx"))
    }

    @Test fun `the whole scan fails when the chosen folder itself is gone`() = runTest {
        val tree = FakeTree().files("nes/Alpha.nes")
        tree.beforeList = { id ->
            if (id == "nes") { tree.failures["root"] = StorageProblem.Missing; tree.failures["nes"] = StorageProblem.Missing }
        }
        try {
            scan(tree)
            fail("should not have finished")
        } catch (e: StorageException) {
            assertEquals(StorageProblem.Missing, e.problem)
        }
    }

    @Test fun `folders that lead back to themselves are read once`() = runTest {
        val tree = FakeTree().files("nes/in/Alpha.nes").link("nes", inside = "nes/in")
        val index = scan(tree)
        assertEquals(1, index.games.size)
        assertTrue(index.issues.isEmpty())
        assertEquals(tree.listed.distinct(), tree.listed)
    }

    @Test fun `folders that never end are given up on`() = runTest {
        val tree = FakeTree().files("nes/" + "loop/".repeat(30) + "Alpha.nes", "nes/Beta.nes")
        val index = scan(tree)
        assertEquals(listOf("Beta"), index.titles("nes"))
        assertTrue(index.issues.isEmpty())
    }

    @Test fun `a folder with far too much in it fails instead of filling the memory`() = runTest {
        listOf(
            FakeTree().files(*Array(50) { "nes/$it.nes" }),
            FakeTree().folders(*Array(50) { "nes/$it" }),
            FakeTree().files(*Array(50) { "nes/$it.txt" }),
        ).forEach { tree ->
            try {
                scan(tree, limits = ScanLimits(documents = 20))
                fail("should not have finished")
            } catch (e: StorageException) {
                assertEquals(StorageProblem.TooLarge, e.problem)
            }
        }
    }

    @Test fun `a large library is read once, folder by folder`() = runTest {
        val tree = FakeTree()
        repeat(100) { folder -> tree.files(*Array(100) { "nes/$folder/Game $it.nes" }) }
        repeat(500) { tree.files("psx/$it/disc.bin").text("psx/$it/Disc $it.cue", "FILE disc.bin BINARY") }
        val index = scan(tree)
        assertEquals(mapOf("nes" to 10_000, "psx" to 500), index.counts)
        assertEquals(1 + 1 + 100 + 1 + 500, tree.listed.size)
        assertEquals(500, tree.read.size)
        assertEquals("every folder that is kept leads up to the chosen one", 1, index.folders.count { it.parent == null })
    }

    @Test fun `folders above a game can be followed to the top`() = runTest {
        val index = scan(FakeTree().files("notes/a.txt", "roms/psx/in/Alpha.chd", "nes/empty/x.txt"))
        val names = generateSequence(index.games.single().file.folder as Int?) { index.folders[it].parent }.map { index.folders[it].name }
        assertEquals(listOf("in", "psx", "roms", "Games"), names.toList())
        assertEquals(4, index.folders.size)
    }

    @Test fun `the list of issues has an end but the count is true`() = runTest {
        val tree = FakeTree()
        repeat(12) { tree.text("psx/$it.m3u", "gone.chd") }
        val index = scan(tree, limits = ScanLimits(issues = 5))
        assertEquals(5, index.issues.size)
        assertEquals(12, index.issueCount)
    }

    @Test fun `scanning changes nothing`() = runTest {
        val tree = FakeTree().files("psx/1.chd", "nes/Alpha.nes").text("psx/Set.m3u", "1.chd")
        val before = tree.snapshot()
        scan(tree)
        assertEquals(before, tree.snapshot())
    }

    @Test fun `progress only goes up and ends at the total`() = runTest {
        val seen = mutableListOf<ScanProgress>()
        val index = scan(FakeTree().files("nes/Alpha.nes", "nes/a/Beta.nes", "psx/Gamma.chd"), onProgress = seen::add)
        assertEquals(index.games.size, seen.last().games)
        assertEquals(3, seen.last().files)
        assertTrue(seen.zipWithNext().all { (a, b) -> b.folders >= a.folders && b.files >= a.files && b.games >= a.games && (b.share ?: 0f) >= (a.share ?: 0f) })
        assertEquals(1f, seen.last().share)
        assertEquals(2 to 2, seen.last().systemsDone to seen.last().systemsTotal)
    }

    // Launching later

    @Test fun `a launch reference names the document and its parts, never a path`() = runTest {
        val index = scan(FakeTree().files("psx/1.chd").text("psx/Set.m3u", "1.chd"))
        val game = index.games.single()
        assertEquals(LaunchReference(TREE, "psx/Set.m3u", "Set.m3u", listOf("psx/1.chd"), isComplete = true), index.launchReference(game.id))
        assertNull(index.launchReference("unknown"))
    }

    @Test fun `a shortcut is called what its game is called`() = runTest {
        val switch = listOf(system("switch", "nsp", "nutshell"))
        val tree = FakeTree().files(
            "switch/Star Racer Z-A [0100ab00CD00E000].nutshell", "switch/[0100AB00CD00E001].nutshell", "switch/Moon [Demo].nutshell",
            "switch/Own Name [0100AB00CD00E002].nsp",
        )
        val index = LibraryScanner(switch).scan(tree, TREE, null, at = 1)
        assertEquals(setOf("Star Racer Z-A", "[0100AB00CD00E001]", "Moon [Demo]", "Own Name [0100AB00CD00E002]"), index.titles("switch").toSet())
    }

    @Test fun `the browser leaves out hidden games, and systems with nothing else`() = runTest {
        val index = scan(FakeTree().files("psx/Alpha.chd", "nes/Beta.nes", "nes/Gamma.nes"))
        val hidden = index.games.filter { it.title != "Gamma" }.map { it.id }.toSet()
        val entries = index.entriesFor(Systems, hidden)
        assertEquals(listOf("Gamma"), entries.flatMap { entry -> entry.games.map { it.title } })
    }

    @Test fun `the browser gets one entry per system that has games, in catalog order`() = runTest {
        val entries = scan(FakeTree().files("psx/Alpha.chd", "nes/Beta.nes")).entriesFor(Systems)
        assertEquals(listOf("nes", "psx"), entries.map { it.system.id })
        assertTrue(entries.none { it.isSample })
        assertEquals("Beta", entries.first().games.single().title)
    }
}
