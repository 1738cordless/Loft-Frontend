package dev.cordless.loft.data.emulators

import dev.cordless.loft.data.catalog.CatalogParser
import dev.cordless.loft.data.catalog.CatalogResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BundledEmulatorsTest {
    private val catalog = bundled()
    private val set = EmulatorSet(catalog.emulators)
    private val systems = (CatalogParser.parse(File("src/main/assets/catalog/systems.json").readText()) as CatalogResult.Valid).catalog.systems

    private fun plan(ref: String, name: String, parts: List<String> = emptyList(), paths: PathResolver = NoPaths): PlanResult {
        val option = set.option(ref)!!
        val game = GameToLaunch("g", option.systems.first(), name, URI, parts)
        return planLaunch(option, build(option.emulator.packages.first()), game, 0, paths)
    }

    private fun first(ref: String, name: String, parts: List<String> = emptyList(), paths: PathResolver = NoPaths) =
        (plan(ref, name, parts, paths) as PlanResult.Ready).plan.attempts.first()

    @Test
    fun `nothing claims to have run on a device`() {
        assertTrue(catalog.emulators.none { it.status == EvidenceStatus.DeviceVerified })
        assertTrue(catalog.emulators.all { "Not run on a device yet." in it.notes })
    }

    @Test
    fun `every source is pinned to a version, so it can be read again`() {
        val loose = catalog.emulators.flatMap { it.evidence.sources }.filter { "/blob/master/" in it || "/blob/main/" in it }
        assertEquals(emptyList<String>(), loose)
    }

    @Test
    fun `every option makes a plan for each file it says it opens, in every build`() {
        set.options.forEach { option ->
            option.emulator.packages.forEach { packageName ->
                option.extensions.forEach { extension ->
                    val name = if (extension.isEmpty()) "584111F7" else "It's a Gäme (日本) v1.0.$extension"
                    val id = if (option.needsGameId(extension)) "1234" else null
                    val game = GameToLaunch("g", option.systems.first(), name, URI, id = id)
                    val result = planLaunch(option, build(packageName), game, null, { "/storage/games/Game/inside/$name" })
                    val attempts = (result as? PlanResult.Ready ?: error("${option.ref} $extension: $result")).plan.attempts
                    val meant = option.emulator.profiles.filter { it.opens(extension) }.map { it.id }
                    assertEquals("${option.ref} $extension", meant, attempts.map { it.profileId })
                    assertTrue(option.ref, meant.isNotEmpty())
                    attempts.forEach { attempt ->
                        assertEquals(packageName, attempt.packageName)
                        val texts = listOfNotNull(attempt.action, attempt.data) + attempt.extras.values.map { it.toString() }
                        assertTrue(option.ref, texts.none { '{' in it || '}' in it })
                    }
                }
            }
        }
    }

    /** By emulator, the endings that fail in this way without a path and without an id. */
    private fun stoppedBy(problem: LaunchProblem) = set.options.flatMap { option ->
        option.extensions.filter {
            planLaunch(option, build(option.emulator.packages.first()), GameToLaunch("g", "s", "a.$it".removeSuffix("."), URI), null) == PlanResult.Blocked(problem)
        }.map { option.emulator.id to it }
    }.groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }

    @Test
    fun `only these are stopped without a path, and nothing is made up for them`() {
        val stopped = stoppedBy(LaunchProblem.NeedsFilePath)
        assertEquals(setOf("retroarch", "aps3e", "armsx3", "winlator-cmod", "bannerlator"), stopped.keys)
        assertEquals(setOf("sfo"), stopped["aps3e"])
        assertEquals(setOf("sfo"), stopped["armsx3"])
        assertEquals(setOf("desktop"), stopped["winlator-cmod"])
    }

    @Test
    fun `only these need an id, which the file has to say`() {
        val stores = setOf("steam", "epic", "gog", "amazon", "pcgame")
        assertEquals(
            mapOf(
                "vita3k" to setOf("psvita", "vpk", "zip", "pkg", "sfo"),
                "vita3k-plus" to setOf("psvita", "vpk", "zip", "pkg", "sfo"), "aps3e" to setOf("ps3"), "armsx3" to setOf("ps3"),
                "gamenative" to stores, "droiddeck" to stores, "gamehub-lite" to setOf("steam"),
                "scummvm" to setOf("scummvm"),
            ),
            stoppedBy(LaunchProblem.NoGameId),
        )
    }

    private fun byId(ref: String, name: String, id: String): IntentPlan {
        val option = set.option(ref)!!
        val game = GameToLaunch("g", option.systems.first(), name, URI, id = id)
        return (planLaunch(option, build(option.emulator.packages.first()), game, 0) as PlanResult.Ready).plan.attempts.first()
    }

    @Test
    fun `Vita3K Plus uses its own package but the original Java namespace and an installed title ID`() {
        val order = systems.first { it.id == "psvita" }.emulators
        val plus = "org.vita3kplus.emulator"
        fun choose(vararg packages: String) =
            (chooseEmulator(set, EmulatorChoices(), "psvita", "g", "a.psvita", order, packages.associateWith(::build)) as ChoiceResult.Chosen).option.ref
        assertTrue("vita3k-plus" in order)
        assertEquals("vita3k", choose("org.vita3k.emulator", plus))
        assertEquals("vita3k-plus", choose(plus))
        val launch = byId("vita3k-plus", "a.psvita", "PCSF00007")
        assertEquals(plus, launch.packageName)
        assertEquals("org.vita3k.emulator.Emulator", launch.activity)
        assertEquals(null, launch.action)
        assertEquals(null, launch.data)
        assertEquals(mapOf("title_id" to ExtraValue.Text("PCSF00007")), launch.extras)
        assertEquals(setOf(LaunchFlag.NewTask, LaunchFlag.SingleTop), launch.flags)
        assertTrue(launch.readableUris.isEmpty())
    }

    @Test
    fun `an installed game is started by its id and nothing else`() {
        assertEquals(mapOf("AppStartParameters" to ExtraValue.Texts(listOf("-r", "PCSF00007"))), byId("vita3k", "a.psvita", "PCSF00007").extras)
        assertEquals(
            ExtraValue.Text("/storage/emulated/0/Android/data/aenu.aps3e.premium/files/aps3e/config/dev_hdd0/game/NPUB30133"),
            byId("aps3e", "a.ps3", "NPUB30133").extras["game_dir"],
        )
        val epic = byId("gamenative", "a.epic", "17")
        assertEquals(mapOf("app_id" to ExtraValue.Whole(17), "game_source" to ExtraValue.Text("EPIC")), epic.extras)
        assertEquals(emptyList<String>(), epic.readableUris)
        assertEquals(ExtraValue.Text("CUSTOM_GAME"), byId("droiddeck", "a.pcgame", "17").extras["game_source"])
    }

    @Test
    fun `a game that is a folder is handed over as that folder`() {
        val attempt = first("aps3e", "PARAM.SFO", paths = { "/storage/1234-ABCD/ps3/Game/PS3_GAME/PARAM.SFO" })
        assertEquals(mapOf("game_dir" to ExtraValue.Text("/storage/1234-ABCD/ps3/Game")), attempt.extras)
    }

    @Test
    fun `Switch 2 starts with Prism Native, and a guess is asked about first`() {
        val everything = set.packages.associateWith(::build)
        fun choose(system: String, name: String, installed: Map<String, InstalledPackage> = everything) =
            chooseEmulator(set, EmulatorChoices(), system, "g", name, systems.first { it.id == system }.emulators, installed)
        assertEquals("prism-native", set.optionsFor("switch2").first().ref)
        listOf("a.nup", "a.nsp", "a.nutshell").forEach { assertEquals(it, "prism-native", (choose("switch2", it) as ChoiceResult.Chosen).option.ref) }
        assertEquals("gamenative", (choose("steam", "a.steam") as ChoiceResult.Chosen).option.ref)
        val guess = choose("steam", "a.steam", mapOf("gamehub.lite" to build("gamehub.lite")))
        assertEquals(listOf("gamehub-lite"), (guess as ChoiceResult.AskFirst).options.map { it.ref })
    }

    @Test
    fun `a playlist reaches Dolphin as its discs, and a single disc as itself`() {
        assertEquals(listOf("content://d/1", "content://d/2"), first("dolphin", "Two discs.m3u", listOf("content://d/1", "content://d/2")).readableUris)
        val single = first("dolphin", "One.rvz")
        assertEquals(listOf(URI), single.readableUris)
        assertEquals("its filter has no data", null, single.data)
    }

    @Test
    fun `SeedlessDS is opened through its door for frontends, with the address of the game`() {
        val attempt = first("seedlessds", "a.nds")
        assertEquals("com.seedlessds.app.LaunchGame", attempt.activity)
        assertEquals(mapOf("rom_uri" to ExtraValue.Text(URI)), attempt.extras)
        assertEquals("it may read the game", listOf(URI), attempt.readableUris)
    }

    @Test
    fun `RetroArch gets the core and the path it was told, never one made from the address`() {
        val attempt = first("retroarch:swanstation", "a.chd", paths = { "/storage/1234-ABCD/psx/a.chd" })
        assertEquals(ExtraValue.Text("/storage/1234-ABCD/psx/a.chd"), attempt.extras["ROM"])
        assertEquals(
            ExtraValue.Text("/data/data/com.retroarch.aarch64/cores/swanstation_libretro_android.so"), attempt.extras["LIBRETRO"],
        )
        assertEquals(emptyList<String>(), attempt.readableUris)
    }

    @Test
    fun `WatermelonDS gets its own action, and DS opens in it or in SeedlessDS`() {
        val option = set.option("watermelonds")!!
        option.emulator.packages.forEach { packageName ->
            val plan = (planLaunch(option, build(packageName), GameToLaunch("g", "nds", "a.nds", URI), null) as PlanResult.Ready).plan
            assertEquals("$packageName.LAUNCH_ROM", plan.attempts.single().action)
        }
        val order = systems.first { it.id == "nds" }.emulators
        fun opensIn(vararg packages: String) =
            (chooseEmulator(set, EmulatorChoices(), "nds", "g", "a.nds", order, packages.associateWith(::build)) as ChoiceResult.Chosen).option.ref
        assertEquals("watermelonds", opensIn("me.magnum.melondualds"))
        assertEquals("seedlessds", opensIn("me.magnum.melondualds", "com.seedlessds.app"))
        assertEquals("melonDS is not offered", null, set.option("melonds"))
    }

    @Test
    fun `ScummVM is told the target in an address of its own`() {
        val attempt = byId("scummvm", "a.scummvm", "scumm:made-up")
        assertEquals("org.scummvm.scummvm.SplashActivity", attempt.activity)
        assertEquals("scummvm:scumm:made-up", attempt.data)
        assertEquals(emptyList<String>(), attempt.readableUris)
    }

    @Test
    fun `MAME4droid is told which kind of archive it gets`() {
        assertEquals("application/zip", first("mame4droid", "a.zip").mimeType)
        assertEquals("application/x-7z-compressed", first("mame4droid", "a.7z").mimeType)
    }

    @Test
    fun `Azahar RF goes before Azahar when both are installed`() {
        val both = listOf("org.azahar_emu.azahar", "io.github.rfandango.azahar").associateWith(::build)
        val chosen = chooseEmulator(set, EmulatorChoices(), "n3ds", "g", "a.cci", emptyList(), both) as ChoiceResult.Chosen
        assertEquals("azahar-rf", chosen.option.ref)
        assertEquals("io.github.rfandango.azahar", (plan("azahar-rf", "a.cci") as PlanResult.Ready).plan.packageName)
    }

    @Test
    fun `Prism Native gets an address through its door for frontends`() {
        val attempt = first("prism-native", "Game [0100000000000000].nutshell")
        assertEquals("dev.nxnative.android.onyx", attempt.packageName)
        assertEquals("dev.peanuts.launch.LaunchActivity", attempt.activity)
        assertEquals(URI, attempt.data)
        assertEquals(listOf(URI), attempt.readableUris)
        val both = listOf("dev.eden.eden_emulator", "dev.nxnative.android.onyx").associateWith(::build)
        fun pick(name: String) = (chooseEmulator(set, EmulatorChoices(), "switch", "g", name, emptyList(), both) as ChoiceResult.Chosen).option.ref
        assertEquals("prism-native", pick("a.nutshell"))
        assertEquals("prism-native", pick("a.nup"))
        assertEquals("eden", pick("a.nsp"))
    }

    @Test
    fun `endings whose parts would be out of reach are not promised`() {
        listOf("duckstation", "flycast", "saturn-emu", "md-emu", "pce-emu", "armsx2").forEach { ref ->
            listOf("cue", "m3u", "gdi").forEach { assertFalse("$ref $it", set.option(ref)!!.opens(it)) }
        }
    }

    @Test
    fun `the systems Loft lists today have something to play them with`() {
        val alone = systems.filter { set.optionsFor(it.id, it.emulators).isEmpty() }
        assertEquals("apps open by themselves", setOf("androidgames", "androidapps"), alone.map { it.id }.toSet())
        assertTrue(alone.all { it.appFiles && it.emulators.isEmpty() })
        val unknown = systems.flatMap { system -> system.emulators.filter { set.option(it)?.supports(system.id) != true }.map { "${system.id} $it" } }
        assertEquals(emptyList<String>(), unknown)
    }

    @Test
    fun `every ending a system lists can be opened by something`() {
        val closed = systems.flatMap { system ->
            val options = set.optionsFor(system.id)
            val listed = system.extensions + listOfNotNull(system.folderGame?.let(::extensionOf), "".takeIf { system.bareFiles })
            listed.filter { ending -> options.none { it.opens(ending) } && !(system.appFiles && ending == "app") }.map { "${system.id} $it" }
        }
        assertEquals(emptyList<String>(), closed)
    }

    @Test
    fun `Android may tell Loft about every package in the list`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertEquals(emptyList<String>(), set.packages.filterNot { "<package android:name=\"$it\" />" in manifest })
    }

    private companion object {
        const val URI = "content://com.android.externalstorage.documents/tree/primary%3AROMs/document/primary%3AROMs%2Fa"
    }
}
