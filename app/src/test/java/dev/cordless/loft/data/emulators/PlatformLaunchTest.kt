package dev.cordless.loft.data.emulators

import dev.cordless.loft.data.catalog.CatalogParser
import dev.cordless.loft.data.catalog.CatalogResult
import dev.cordless.loft.data.catalog.SystemDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.File

/** Walks over every platform that needs an emulator. All file names are made up. */
@RunWith(Parameterized::class)
class PlatformLaunchTest(@Suppress("unused") private val name: String, private val system: SystemDef) {
    private val options = set.optionsFor(system.id, system.emulators)
    private val everything = installed(*set.packages.toTypedArray())

    /** What a scan can list for it, also the file that stands for a whole folder. "" is a file without an ending. */
    private val endings = (system.extensions + listOfNotNull(system.folderGame?.let(::extensionOf), "".takeIf { system.bareFiles })).distinct() -
        setOfNotNull("app".takeIf { system.appFiles })

    private fun fileName(ending: String) = if (ending.isEmpty()) "584111F7" else "Made up v1.0.$ending"

    private fun choose(ending: String, choices: EmulatorChoices = EmulatorChoices(), on: Map<String, InstalledPackage> = everything) =
        chooseEmulator(set, choices, system.id, GAME, fileName(ending), system.emulators, on)

    private fun plan(option: EmulatorOption, packageName: String, ending: String, paths: PathResolver): PlanResult {
        val id = if (option.needsGameId(ending)) "620" else null
        return planLaunch(option, build(packageName), GameToLaunch(GAME, system.id, fileName(ending), URI, id = id), 0, paths)
    }

    private fun holes(attempt: IntentPlan): List<String> =
        (listOfNotNull(attempt.action, attempt.data) + attempt.categories + attempt.extras.values.map { it.toString() })
            .filter { '{' in it || '}' in it }

    @Test
    fun `every ending has an emulator with a complete plan`() {
        endings.forEach { ending ->
            val chosen = choose(ending) as? ChoiceResult.Chosen ?: error("$ending: ${choose(ending)}")
            val result = plan(chosen.option, chosen.build.packageName, ending) { PATH }
            assertTrue("$ending: $result", result is PlanResult.Ready)
        }
    }

    @Test
    fun `an address and a path are both filled in completely, in every build`() {
        for (option in options) for (packageName in option.emulator.packages) for (ending in endings.filter(option::opens)) {
            val who = "${option.ref} $packageName $ending"
            val withPath = (plan(option, packageName, ending) { PATH } as? PlanResult.Ready ?: error(who)).plan
            assertEquals(who, emptyList<String>(), withPath.attempts.flatMap(::holes))
            when (val without = plan(option, packageName, ending, NoPaths)) {
                is PlanResult.Ready -> assertEquals(who, emptyList<String>(), without.plan.attempts.flatMap(::holes))
                is PlanResult.Blocked -> assertEquals(who, LaunchProblem.NeedsFilePath, without.problem)
            }
        }
    }

    @Test
    fun `the default is checked, and RetroArch only goes first where nothing better is known`() {
        val trusted = options.filter { it.isTrusted }
        assertTrue(trusted.isNotEmpty())
        if (trusted.any { it.core == null } && system.id !in retroArchFirst) assertEquals(null, trusted.first().core)
        val cores = options.indexOfFirst { it.core != null }
        if (cores >= 0 && system.id !in retroArchFirst) assertTrue(options.drop(cores).all { it.core != null })
    }

    @Test
    fun `the platform's pick, then the game's own, then back again`() {
        endings.forEach { ending ->
            val fitting = options.filter { it.opens(ending) }
            val forSystem = fitting.last()
            val forGame = fitting.first()
            fun by(choices: EmulatorChoices) = (choose(ending, choices) as ChoiceResult.Chosen).let { it.option.ref to it.by }
            val platform = EmulatorChoices().withSystem(system.id, forSystem.ref)
            assertEquals(forSystem.ref to ChosenBy.System, by(platform))
            assertEquals(forGame.ref to ChosenBy.Game, by(platform.withGame(GAME, forGame.ref)))
            assertEquals(forSystem.ref to ChosenBy.System, by(platform.withGame(GAME, forGame.ref).withGame(GAME, null)))
            assertEquals(ChosenBy.FirstInstalled, by(platform.withSystem(system.id, null)).second)
        }
    }

    @Test
    fun `without the default the next one starts, and a pick that is gone is named`() {
        endings.forEach { ending ->
            val first = (choose(ending) as ChoiceResult.Chosen).option
            val rest = everything - first.emulator.packages.toSet()
            val next = options.firstOrNull { it.opens(ending) && it.emulator.id != first.emulator.id && it.isTrusted }
            val unpicked = choose(ending, on = rest)
            if (next != null) assertEquals(next.ref, (unpicked as ChoiceResult.Chosen).option.ref)

            val gone = choose(ending, EmulatorChoices().withSystem(system.id, first.ref), rest) as ChoiceResult.None
            assertEquals(LaunchProblem.NotInstalled to first.ref, gone.problem to gone.option?.ref)
            assertEquals(next?.ref, gone.others.firstOrNull { it.isTrusted }?.ref)
            assertEquals(first.emulator.name, diagnose(gone.problem, gone.option, gone.others.isNotEmpty(), gone.missing).emulatorName)
        }
    }

    @Test
    fun `with nothing installed the missing emulator is named with its official page`() {
        endings.forEach { ending ->
            val none = choose(ending, on = emptyMap()) as ChoiceResult.None
            val diagnosis = diagnose(none.problem, none.option, none.others.isNotEmpty(), none.missing)
            val expected = (choose(ending) as ChoiceResult.Chosen).option.emulator
            assertEquals(LaunchProblem.NotInstalled, diagnosis.problem)
            assertEquals(expected.name, diagnosis.emulatorName)
            assertNotNull(diagnosis.officialSource)
            assertEquals(LaunchFix.GetEmulator, diagnosis.fixes.first())
        }
    }

    companion object {
        private const val GAME = "made-up"
        private const val URI = "content://com.android.externalstorage.documents/tree/primary%3AROMs/document/primary%3AROMs%2Fa"
        private const val PATH = "/storage/emulated/0/ROMs/made-up/inside/file"

        private val set = EmulatorSet(bundled().emulators)

        /** Amiberry copies a game into its own storage at every start, so it waits for the player's pick. */
        private val retroArchFirst = setOf("amiga")

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun platforms(): List<Array<Any>> =
            (CatalogParser.parse(File("src/main/assets/catalog/systems.json").readText()) as CatalogResult.Valid).catalog.systems
                .filterNot { it.emulators.isEmpty() && it.appFiles }
                .map { arrayOf(it.id, it) }
    }
}
