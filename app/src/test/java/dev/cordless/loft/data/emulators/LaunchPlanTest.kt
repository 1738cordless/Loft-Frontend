package dev.cordless.loft.data.emulators

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class LaunchPlanTest {
    private fun plan(
        def: EmulatorDef,
        game: GameToLaunch = game(),
        core: CoreDef? = null,
        paths: PathResolver = NoPaths,
        allowIncomplete: Boolean = false,
    ) = planLaunch(EmulatorOption(def, core), build(def.packages.first()), game, 4, paths, allowIncomplete)

    private fun attempts(result: PlanResult) = (result as PlanResult.Ready).plan.attempts

    @Test
    fun `placeholders are filled once, whatever the name holds`() {
        val extras = mapOf(
            "name" to ExtraDef(ExtraType.Text, "{file.name}"),
            "base" to ExtraDef(ExtraType.Text, "<{file.basename}|{package}>"),
            "on" to ExtraDef(ExtraType.YesNo, "true"),
            "slot" to ExtraDef(ExtraType.Whole, "3"),
            "big" to ExtraDef(ExtraType.BigWhole, "9999999999"),
            "address" to ExtraDef(ExtraType.Address, "{file.uri}"),
        )
        listOf("It's \"two\" words", "ポケット é ñ", "\$1 \\2 {package}", "v1.0 (E)").forEach { title ->
            val attempt = attempts(plan(emulator("one", profiles = listOf(addressProfile(extras = extras))), game("$title.rom"))).single()
            assertEquals(ExtraValue.Text("$title.rom"), attempt.extras["name"])
            assertEquals(ExtraValue.Text("<$title|test.one>"), attempt.extras["base"])
            assertEquals(ExtraValue.YesNo(true), attempt.extras["on"])
            assertEquals(ExtraValue.Whole(3), attempt.extras["slot"])
            assertEquals(ExtraValue.BigWhole(9999999999), attempt.extras["big"])
            assertEquals(ExtraValue.Address(game().uri), attempt.extras["address"])
            assertEquals(game().uri, attempt.data)
        }
    }

    @Test
    fun `a missing or unknown value never leaves a hole`() {
        assertNull(Placeholder.fill("{core}", emptyMap()))
        assertNull(Placeholder.fill("{nope}", emptyMap()))
        assertNull(Placeholder.fill("{package", mapOf(Placeholder.Package to "a")))
        assertEquals("plain", Placeholder.fill("plain", emptyMap()))
    }

    @Test
    fun `without a path a path emulator is stopped`() {
        val def = emulator("one", profiles = listOf(pathProfile()))
        assertEquals(PlanResult.Blocked(LaunchProblem.NeedsFilePath), plan(def))
        assertEquals(PlanResult.Blocked(LaunchProblem.NeedsFilePath), plan(def, paths = { it }))
        val attempt = attempts(plan(def, paths = { "/storage/a b/It's.rom" })).single()
        assertEquals(ExtraValue.Text("/storage/a b/It's.rom"), attempt.extras["ROM"])
        assertEquals(emptyList<String>(), attempt.readableUris)
    }

    @Test
    fun `an emulator that takes both goes on with the address`() {
        val def = emulator("one", profiles = listOf(pathProfile(), addressProfile()))
        assertEquals(listOf("view"), attempts(plan(def)).map { it.profileId })
        assertEquals(listOf("path", "view"), attempts(plan(def, paths = { "/a" })).map { it.profileId })
        plan(emulator("two"), paths = { fail("nobody needs a path here").let { null } })
    }

    @Test
    fun `every part may be read, once, after the game itself`() {
        val game = game("Two.rom", listOf("content://p/1", "content://p/2", "content://p/1"))
        assertEquals(listOf(game.uri, "content://p/1", "content://p/2"), attempts(plan(emulator("one"), game)).single().readableUris)
        val discs = emulator("one", profiles = listOf(addressProfile(data = null, clip = ClipContent.Discs)))
        assertEquals(listOf("content://p/1", "content://p/2"), attempts(plan(discs, game)).single().readableUris)
        assertEquals(listOf(game.uri), attempts(plan(discs)).single().readableUris)
    }

    @Test
    fun `a missing disc and a wrong ending stop the launch`() {
        assertEquals(PlanResult.Blocked(LaunchProblem.IncompleteSet), plan(emulator("one"), game(isComplete = false)))
        assertEquals(1, attempts(plan(emulator("one"), game(isComplete = false), allowIncomplete = true)).size)
        assertEquals(PlanResult.Blocked(LaunchProblem.FileTypeUnsupported), plan(emulator("one"), game("Game.xyz")))
        assertEquals(PlanResult.Blocked(LaunchProblem.FileTypeUnsupported), plan(emulator("one"), game("noending")))
        assertEquals(1, attempts(plan(emulator("one", extensions = emptyList()), game("Game.xyz"))).size)
    }

    @Test
    fun `the display is passed on as it is`() {
        val option = EmulatorOption(emulator("one"))
        listOf(null, 0, 4).forEach {
            assertEquals(it, (planLaunch(option, build("test.one"), game(), it) as PlanResult.Ready).plan.displayId)
        }
    }

    @Test
    fun `the core ends up in the plan`() {
        val core = CoreDef("c_1", "C", listOf("alpha"), listOf("rom"))
        val def = emulator("home", emptyList(), emptyList(), cores = listOf(core),
            profiles = listOf(pathProfile(mapOf("ROM" to "{file.path}", "CORE" to "/cores/{core}.so"))))
        assertEquals(ExtraValue.Text("/cores/c_1.so"), attempts(plan(def, core = core, paths = { "/a" })).single().extras["CORE"])
    }
}
