package dev.cordless.loft.data.library

import dev.cordless.loft.core.storage.StorageProblem
import dev.cordless.loft.data.catalog.CatalogParser
import dev.cordless.loft.data.catalog.CatalogResult
import dev.cordless.loft.data.catalog.SystemDef
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a scan takes for a game and what it passes over, with the real list of systems. */
class ScanRulesTest {
    private val catalog = (CatalogParser.parse(File("src/main/assets/catalog/systems.json").readText()) as CatalogResult.Valid).catalog.systems

    private suspend fun scan(tree: FakeTree, previous: GameIndex? = null, systems: List<SystemDef> = catalog) =
        LibraryScanner(systems).scan(tree, TREE, previous, at = 1)

    private fun GameIndex.titles(system: String) = gamesOf(system).map { it.title }
    private fun GameIndex.isClean() = assertEquals(emptyList<ScanIssue>(), issues)

    // Folders

    @Test fun `a card full of folders that are no systems has no issues`() = runTest {
        val tree = FakeTree()
            .files("psv/Alpha [PCSE00001].psvita", "steam/Beta.steam", "epic/Gamma.epic", "snes/Delta.sfc", "switch2/Eps [0400AB00CD00E000].nsp")
            .files("nds firmware/Odd.nds", "emulators/tool.apk", "emulators/nes/Wrong.nes", "games/readme.txt", "_windows/Old.desktop", "Holiday/a.jpg")
            .files("bios/scph1001.bin", "bios/psx/scph5501.iso", "Android/data/x.nes", "roms2/gba/Zeta.gba")
            .folders("ps3", "pc", "xbox360", "androidgames", "androidapps", "windows")
        val index = scan(tree)
        index.isClean()
        assertEquals(0, index.issueCount)
        assertTrue(index.unknownFolders.isEmpty())
        assertEquals(mapOf("snes" to 1, "gba" to 1, "psvita" to 1, "switch2" to 1, "steam" to 1, "epic" to 1), index.counts)
        listOf("nds firmware", "emulators", "_windows", "Holiday", "bios", "Android").forEach { assertFalse(it, it in tree.listed) }
    }

    @Test fun `systems with no game file are in no list and no count`() = runTest {
        val tree = FakeTree().folders("ps3", "gba/empty/deeper").files("snes/systeminfo.txt", "nes/bios/Alpha.nes", "gb/[BIOS] Boot.gb", "psx/Real.chd")
        val index = scan(tree)
        assertEquals(setOf("psx"), index.counts.keys)
        assertEquals(listOf("psx"), index.entriesFor(catalog).map { it.system.id })
        assertTrue(index.gamesOf("snes").isEmpty())
        assertTrue("folders without games are not kept", index.folders.map { it.name } == listOf("Games", "psx"))
        val nothing = scan(FakeTree().folders("ps3", "gba"))
        assertTrue(nothing.counts.isEmpty() && nothing.entriesFor(catalog).isEmpty() && nothing.issueCount == 0)
    }

    @Test fun `installers and helpers next to a computer game are not games`() = runTest {
        val tree = FakeTree().files("pc/Comet/COMET.EXE", "pc/Comet/SETUP.EXE", "pc/Comet/DOS4GW.EXE", "pc/Comet/Install.bat", "pc/Setup Rally.exe")
        assertEquals(setOf("COMET", "Setup Rally"), scan(tree).titles("pc").toSet())
    }

    @Test fun `without a system folder next to them, other folders are looked into`() = runTest {
        val tree = FakeTree().files("My Stuff/old/nes/Alpha.nes", "Download/nes/Never.nes", "a/b/c/nes/Too Deep.nes")
        assertEquals(listOf("Alpha"), scan(tree).titles("nes"))
    }

    @Test fun `folders that gather systems are looked into, also next to systems`() = runTest {
        val tree = FakeTree().files("psx/Alpha.chd", "Nintendo/snes/Beta.sfc", "Sony/PSP/Gamma.iso", "games/loose.nes", "Consoles/Sega/Mega Drive/Delta.md")
        val index = scan(tree)
        assertEquals(mapOf("snes" to 1, "megadrive" to 1, "psx" to 1, "psp" to 1), index.counts)
        index.isClean()
    }

    @Test fun `the chosen folder may be a system, or only be called like one`() = runTest {
        assertEquals(listOf("Alpha"), scan(FakeTree("psp").files("Alpha.iso")).titles("psp"))
        assertEquals(listOf("Alpha"), scan(FakeTree("_windows").files("Alpha.desktop")).titles("windows"))
        val card = scan(FakeTree("SWITCH").files("psx/Alpha.chd", "gba/Beta.gba", "switch/Gamma.nsp"))
        assertEquals(mapOf("gba" to 1, "psx" to 1, "switch" to 1), card.counts)
        val family = scan(FakeTree().files("PlayStation/PS1/Alpha.chd", "PlayStation/ps2/Beta.iso", "PlayStation/psp/Gamma.iso"))
        assertEquals(mapOf("psx" to 1, "ps2" to 1, "psp" to 1), family.counts)
    }

    @Test fun `no system is called like a folder that is passed over`() {
        catalog.forEach { system ->
            (system.folders + system.id + system.name).forEach { assertFalse("$it of ${system.id}", isClosed(it) || isGathering(it)) }
        }
    }

    @Test fun `only a refused folder that matters is told`() = runTest {
        val tree = FakeTree().files("psx/Alpha.chd", "gba/x.gba", "roms/nes/y.nes", "stuff/a.txt")
        listOf("gba", "roms", "stuff").forEach { tree.failures[it] = StorageProblem.AccessLost }
        val index = scan(tree)
        assertEquals(listOf(ScanIssue(IssueKind.FolderUnreadable, "gba", "gba"), ScanIssue(IssueKind.FolderUnreadable, "roms")), index.issues)
        val inner = FakeTree().files("a/x.txt", "b/nes/Alpha.nes")
        val before = scan(inner)
        inner.failures["a"] = StorageProblem.AccessLost
        assertTrue(scan(inner).issues.isEmpty())
        inner.failures["b"] = StorageProblem.AccessLost
        val after = scan(inner, before)
        assertEquals("it had games before", listOf("b"), after.issues.map { it.name })
        assertTrue(after.gamesOf("nes").single().isUnconfirmed)
    }

    // Files that are no games

    @Test fun `folders with what comes with games are not read`() = runTest {
        val extras = listOf("BIOS", "firmware", "Keys", "saves", "states", "cheats", "textures", "media", "images", "videos", "manuals", "Updates", "DLC", "save-states")
        val tree = FakeTree().files("gba/Alpha.gba", "gba/Hacks/Beta.gba", "gba/_Best/Gamma.gba", *extras.map { "gba/$it/No.gba" }.toTypedArray())
        val index = scan(tree)
        assertEquals(listOf("Alpha", "Beta", "Gamma"), index.titles("gba"))
        assertEquals("nothing in them is even listed", 4, tree.listed.size)
    }

    @Test fun `files of the console itself are passed over`() = runTest {
        val tree = FakeTree().files(
            "gba/gba_bios.gba", "gba/[BIOS] Handheld (World).gba", "gba/GBA-BIOS.zip", "nds/bios7.zip", "nds/BIOSNDS9.nds", "nds/firmware.nds",
            "psx/scph1001.iso", "psx/SCPH-70012.iso", "dreamcast/dc_boot.chd", "pcengine/syscard3.pce", "pcengine/Syscard2U.pce", "fds/disksys.fds",
            "arcade/neogeo.zip", "arcade/pgm.zip", "neogeo/NeoGeo.zip", "intellivision/exec.bin", "colecovision/coleco.rom", "msx/MSX2EXT.ROM",
            "megadrive/bios_MD.bin", "mastersystem/bios_U.sms", "sega32x/32X_G_BIOS.BIN",
        )
        val index = scan(tree)
        assertEquals(emptyList<String>(), index.games.map { it.file.name })
        index.isClean()
    }

    @Test fun `a real game is never taken for one of those`() = runTest {
        val names = listOf(
            "gba/Bios Fear.gba", "gba/Firmware Fighter.gba", "gba/The Bios.gba", "gba/Symbios.gba", "gba/Boot Camp.gba", "gba/Update (USA).gba", "gba/Hero [DLC].gba",
            "arcade/neobattle.zip", "arcade/exec.zip", "psx/scph.chd", "psx/Scph1001 Story.chd", "nds/Coleco.nds", "snes/Disk Saver.sfc", "nes/neogeo.nes",
            "gba/Saves the Day/Saves the Day.gba", "gba/Keys of Time/Keys.gba", "pcengine/Syscard Quest.pce",
        )
        assertEquals(names.toSet(), scan(FakeTree().files(*names.toTypedArray())).games.map { it.file.documentId }.toSet())
    }

    @Test fun `updates and extra content of Switch games are no games`() = runTest {
        val games = listOf(
            "Star [0100AB00CD00E000][v0].nsp", "Moon [0100ab00cd012000].xci", "Plain.nsp", "Sun [DLC Included].nsp", "Mars (Update 3).nsp",
            "All [0100AB00CD010000][UPD][DLC].xci", "Set [0100AB00CD014000][0100AB00CD014800].nsp",
        )
        val others = listOf(
            "Star [0100AB00CD00E800][v65536].nsp", "Star [0100AB00CD00F001].nsp", "Moon [UPD].nsp", "Moon [dlc].nsz", "Moon (DLC).nsp", "Moon [Update][0100AB00CD012000].nsp",
        )
        listOf("switch", "switch2").forEach { system ->
            val index = scan(FakeTree().files(*(games + others).map { "$system/$it" }.toTypedArray()))
            assertEquals(games.filter { system == "switch" || it.endsWith("nsp") }.toSet(), index.gamesOf(system).map { it.file.name }.toSet())
        }
    }

    // One folder, one game

    @Test fun `a folder with the right file in it is one game and is not looked through`() = runTest {
        val tree = FakeTree().files(
            "ps3/Alpha Quest/PS3_GAME/PARAM.SFO", "ps3/Alpha Quest/PS3_GAME/USRDIR/data.iso", "ps3/Alpha Quest/PS3_UPDATE/x.iso", "ps3/Alpha Quest/big.iso",
            "ps3/Beta.ps3/ps3_game/param.sfo", "ps3/Gamma.iso", "ps3/RPG/Delta/PS3_GAME/PARAM.SFO",
            "psvita/PCSE00001/sce_sys/param.sfo", "psvita/PCSE00001/data/deep/file.zip", "psvita/Eps [PCSE00002].psvita",
            "xbox360/Zeta/default.xex", "xbox360/Zeta/media/other.xex", "xbox360/Zeta/tool.xex",
        )
        val index = scan(tree)
        assertEquals(listOf("Alpha Quest", "Beta", "Delta", "Gamma"), index.titles("ps3"))
        assertEquals(listOf("Eps", "PCSE00001"), index.titles("psvita"))
        assertEquals(listOf("Zeta"), index.titles("xbox360"))
        val game = index.gamesOf("ps3").first()
        assertEquals("ps3/Alpha Quest/PS3_GAME/PARAM.SFO", game.file.documentId)
        val path = generateSequence(game.file.folder as Int?) { index.folders[it].parent }.map { index.folders[it].name }.toList()
        assertEquals(listOf("PS3_GAME", "Alpha Quest", "ps3", "Games"), path)
        assertTrue(game.isComplete)
        assertFalse(tree.listed.any { "USRDIR" in it || "PS3_UPDATE" in it || "deep" in it || "Zeta/" in it })
        assertEquals("ids stay", index.games.map { it.id }, scan(tree).games.map { it.id })
        index.isClean()
    }

    @Test fun `a folder that only looks like one game is read like any other`() = runTest {
        val index = scan(FakeTree().files("ps3/Collection/PS3_GAME/notes.txt", "ps3/Collection/Alpha.iso", "ps3/Collection/more/Beta.iso", "xbox360/default.xex"))
        assertEquals(listOf("Alpha", "Beta"), index.titles("ps3"))
        assertEquals("the system's folder is no game", listOf("default"), index.titles("xbox360"))
    }

    @Test fun `a folder game that cannot be opened is kept from last time`() = runTest {
        val tree = FakeTree().files("ps3/Alpha/PS3_GAME/PARAM.SFO")
        val before = scan(tree)
        tree.failures["ps3/Alpha/PS3_GAME"] = StorageProblem.Unavailable
        val after = scan(tree, before)
        assertEquals(before.games.map { it.id to it.title }, after.games.map { it.id to it.title })
        assertTrue(after.games.single().isUnconfirmed)
    }

    @Test fun `packages without an ending are one game each, called after the folder around them`() = runTest {
        val long = "0123456789ABCDEF0123456789ABCDEF01234567"
        val tree = FakeTree()
            .files("xbox360/Alpha/584108FF/00000002/$long", "xbox360/Alpha/584108FF/000B0000/$long")
            .file("xbox360/Alpha/584108FF/000D0000/A$long", ByteArray(3)).file("xbox360/Alpha/584108FF/000D0000/B$long", ByteArray(9))
            .files("xbox360/Beta/$long", "xbox360/Beta/readme")
            .files("xbox360/Gamma/4D5307D1/00007000/4D5307D1", "xbox360/Gamma/4D5307D1/00007000/4D5307D1.data/Data0000")
            .files("xbox360/Set/584108A1/000D0000/$long", "xbox360/Set/584108A2/000D0000/$long")
            .files("xbox360/Content/0000000000000000/584108A3/000D0000/$long", "xbox360/1942/Delta.iso", "xbox360/F00D", "xbox360/Halt.iso")
        val index = scan(tree)
        assertEquals(setOf("Alpha", "Beta", "Gamma", "584108A1", "584108A2", "584108A3", "Delta", "Halt"), index.titles("xbox360").toSet())
        assertEquals("the largest file is the game", "B$long", index.gamesOf("xbox360").first { it.title == "Alpha" }.file.name)
        assertEquals(8, index.games.size)
        assertFalse(tree.listed.any { it.endsWith("00000002") || it.endsWith("000B0000") || it.endsWith(".data") })
        assertTrue("other systems need an ending", scan(FakeTree().files("gba/$long")).games.isEmpty())
    }

    @Test fun `a file with the same name in every game is called after its folder`() = runTest {
        val index = scan(FakeTree().files("psp/Alpha/EBOOT.PBP", "psp/Beta/eboot.pbp", "psp/Beta/Gamma.iso", "psp/EBOOT.PBP"))
        assertEquals(listOf("Alpha", "Beta", "EBOOT", "Gamma"), index.titles("psp"))
    }

    // Lists and shortcuts

    @Test fun `the tracks of a GDI belong to it, and one that makes no sense is still a game`() = runTest {
        val tree = FakeTree().files("dreamcast/Alpha/track01.bin", "dreamcast/Alpha/track 02.raw")
            .text("dreamcast/Alpha/Alpha.gdi", "2\n1 0 4 2352 track01.bin 0\r\n2 450 0 2352 \"track 02.raw\" 0\n")
            .text("dreamcast/Beta.gdi", "?")
            .text("dreamcast/Gamma.gdi", "2\n1 0 4 2352 gone.bin 0\n2 0 4 2352 Alpha/track01.bin 0\n")
        val index = scan(tree)
        assertEquals(listOf("Alpha", "Beta", "Gamma"), index.titles("dreamcast"))
        assertEquals(listOf("track01.bin", "track 02.raw"), index.gamesOf("dreamcast")[0].parts.map { it.name })
        assertTrue(index.gamesOf("dreamcast")[1].isComplete)
        assertEquals(listOf(ScanIssue(IssueKind.PartMissing, "Gamma.gdi", "dreamcast")), index.issues)
    }

    @Test fun `shortcuts are called what people call the game`() {
        val names = mapOf(
            "Star Racer.steam" to "Star Racer", "Star Racer [620].steam" to "Star Racer", "Star_Racer_2.epic" to "Star Racer 2", "Moon.gog" to "Moon",
            "Moon.amazon" to "Moon", "Moon.pcgame" to "Moon", "Moon.exe.desktop" to "Moon", "Moon: Part 2.desktop" to "Moon: Part 2",
            "Sun [PCSE00001].psvita" to "Sun", "PCSE00001.psvita" to "PCSE00001", "[PCSE00001].psvita" to "[PCSE00001]", "Sun (BLUS-30001).ps3" to "Sun",
            "Moon [Demo].steam" to "Moon [Demo]", "Own_Name [1234].iso" to "Own_Name [1234]", "Dr. Who.steam" to "Dr. Who",
        )
        assertEquals(names, names.mapValues { (name, _) -> titleOf(name) })
        assertEquals("My App", titleOf("My_App.app", appFiles = true))
        assertEquals("a 3DS game", "My_App", titleOf("My_App.app"))
        assertTrue(isShortcut("a.STEAM") && isShortcut("a.app", appFiles = true) && !isShortcut("a.app") && !isShortcut("a.nsp"))
    }

    @Test fun `app files are games where the system says so`() = runTest {
        val index = scan(FakeTree().files("androidgames/Star_Racer.app", "androidapps/Notes.app", "epic/Moon.app", "3ds/Sun_X.app", "steam/No.app"))
        assertEquals(listOf("Star Racer"), index.titles("androidgames"))
        assertEquals(listOf("Sun_X"), index.titles("n3ds"))
        assertEquals(mapOf("n3ds" to 1, "epic" to 1, "androidgames" to 1, "androidapps" to 1), index.counts)
    }
}
