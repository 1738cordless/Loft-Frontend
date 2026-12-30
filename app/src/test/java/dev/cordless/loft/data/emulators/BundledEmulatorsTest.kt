package dev.cordless.loft.data.emulators

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BundledEmulatorsTest {
    private val catalog = bundled()
    private val set = EmulatorSet(catalog.emulators)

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
                    val game = GameToLaunch("g", option.systems.first(), "It's a Gäme (日本) v1.0.$extension", URI)
                    val result = planLaunch(option, build(packageName), game, null, { "/storage/games/file.$extension" })
                    val attempts = (result as? PlanResult.Ready ?: error("${option.ref} $extension: $result")).plan.attempts
                    assertEquals(option.emulator.profiles.size, attempts.size)
                    attempts.forEach { attempt ->
                        assertEquals(packageName, attempt.packageName)
                        val texts = listOfNotNull(attempt.action, attempt.data) + attempt.extras.values.map { it.toString() }
                        assertTrue(option.ref, texts.none { '{' in it || '}' in it })
                    }
                }
            }
        }
    }

    @Test
    fun `only the path emulator is stopped without a path`() {
        val blocked = set.options.filter {
            planLaunch(it, build(it.emulator.packages.first()), GameToLaunch("g", "s", "a.${it.extensions.first()}", URI), null) ==
                PlanResult.Blocked(LaunchProblem.NeedsFilePath)
        }
        assertEquals(setOf("retroarch"), blocked.map { it.emulator.id }.toSet())
    }

    @Test
    fun `a playlist reaches Dolphin as its discs, and a single disc as itself`() {
        assertEquals(listOf("content://d/1", "content://d/2"), first("dolphin", "Two discs.m3u", listOf("content://d/1", "content://d/2")).readableUris)
        val single = first("dolphin", "One.rvz")
        assertEquals(listOf(URI), single.readableUris)
        assertEquals("its filter has no data", null, single.data)
    }

    @Test
    fun `melonDS gets its own action for the build that is installed`() {
        val option = set.option("melonds")!!
        val result = planLaunch(option, build("me.magnum.melonds.nightly"), GameToLaunch("g", "nds", "a.nds", URI), 4)
        val attempt = (result as PlanResult.Ready).plan.attempts.single()
        assertEquals("me.magnum.melonds.nightly.LAUNCH_ROM", attempt.action)
        assertEquals(mapOf("uri" to ExtraValue.Text(URI)), attempt.extras)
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
        val listed = Regex(""""id": "([a-z0-9]+)"""").findAll(File("src/main/assets/catalog/systems.json").readText())
            .map { it.groupValues[1] }.toList()
        assertEquals(emptyList<String>(), listed.filter { set.optionsFor(it).isEmpty() })
    }

    private companion object {
        const val URI = "content://com.android.externalstorage.documents/tree/primary%3AROMs/document/primary%3AROMs%2Fa"
    }
}
