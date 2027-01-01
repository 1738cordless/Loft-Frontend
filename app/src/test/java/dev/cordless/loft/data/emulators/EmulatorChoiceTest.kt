package dev.cordless.loft.data.emulators

import dev.cordless.loft.core.settings.LoftJson
import org.junit.Assert.assertEquals
import org.junit.Test

class EmulatorChoiceTest {
    private val set = EmulatorSet(listOf(
        emulator("guess", status = EvidenceStatus.Unverified),
        emulator("one", packages = listOf("test.one.gold", "test.one")),
        emulator("two"),
        emulator("cards", extensions = listOf("card")),
        emulator("elsewhere", systems = listOf("beta")),
    ))

    private fun choose(
        choices: EmulatorChoices = EmulatorChoices(),
        file: String = "Game.rom",
        preferred: List<String> = emptyList(),
        vararg packages: String,
    ) = chooseEmulator(set, choices, "alpha", "g", file, preferred, installed(*packages))

    private fun ref(result: ChoiceResult) = (result as ChoiceResult.Chosen).let { it.option.ref to it.by }

    @Test
    fun `the game's choice beats the system's, which beats the first installed`() {
        val all = arrayOf("test.guess", "test.one", "test.two")
        val both = EmulatorChoices().withSystem("alpha", "two").withGame("g", "one")
        assertEquals("one" to ChosenBy.Game, ref(choose(both, packages = all)))
        assertEquals("two" to ChosenBy.System, ref(choose(both.withGame("g", null), packages = all)))
        assertEquals("one" to ChosenBy.FirstInstalled, ref(choose(packages = all)))
        assertEquals("two" to ChosenBy.FirstInstalled, ref(choose(preferred = listOf("two"), packages = all)))
        assertEquals("two" to ChosenBy.FirstInstalled, ref(choose(preferred = listOf("one"), packages = arrayOf("test.two"))))
    }

    @Test
    fun `the first build that is installed is used`() {
        assertEquals("test.one", (choose(packages = arrayOf("test.one")) as ChoiceResult.Chosen).build.packageName)
        assertEquals("test.one.gold", (choose(packages = arrayOf("test.one", "test.one.gold")) as ChoiceResult.Chosen).build.packageName)
    }

    @Test
    fun `the ending decides who fits, in any case`() {
        assertEquals("cards" to ChosenBy.FirstInstalled, ref(choose(file = "Game.CARD", packages = arrayOf("test.one", "test.cards"))))
        assertEquals(
            ChoiceResult.None(LaunchProblem.FileTypeUnsupported, null, emptyList()),
            choose(file = "Game.xyz", packages = arrayOf("test.one")),
        )
        assertEquals("nothing would help", ChoiceResult.None(LaunchProblem.FileTypeUnsupported, null, emptyList()), choose(file = "Game.xyz"))
        val fixable = choose(file = "Game.card", packages = arrayOf("test.one")) as ChoiceResult.None
        assertEquals(LaunchProblem.FileTypeUnsupported to listOf("cards"), fixable.problem to fixable.missing.map { it.ref })
    }

    @Test
    fun `a system's choice does not stand in the way of a file it could never open`() {
        val cards = EmulatorChoices().withSystem("alpha", "cards")
        assertEquals("two" to ChosenBy.FirstInstalled, ref(choose(cards, packages = arrayOf("test.two", "test.cards"))))
        assertEquals("cards" to ChosenBy.System, ref(choose(cards, file = "Game.card", packages = arrayOf("test.two", "test.cards"))))
        val nothingElse = choose(cards, packages = arrayOf("test.cards")) as ChoiceResult.None
        assertEquals(LaunchProblem.FileTypeUnsupported to "cards", nothingElse.problem to nothingElse.option?.ref)
    }

    @Test
    fun `a choice that can't be used is reported and not swapped`() {
        val gone = choose(EmulatorChoices().withGame("g", "one"), packages = arrayOf("test.two")) as ChoiceResult.None
        assertEquals(LaunchProblem.NotInstalled, gone.problem)
        assertEquals("one", gone.option!!.ref)
        assertEquals(listOf("two"), gone.others.map { it.ref })
        val wrong = choose(EmulatorChoices().withGame("g", "cards"), packages = arrayOf("test.two", "test.cards")) as ChoiceResult.None
        assertEquals(LaunchProblem.FileTypeUnsupported, wrong.problem)
    }

    @Test
    fun `a choice the catalog no longer knows, or for another system, counts as none`() {
        listOf("long-gone", "elsewhere").forEach {
            assertEquals("two" to ChosenBy.FirstInstalled, ref(choose(EmulatorChoices().withGame("g", it), packages = arrayOf("test.two", "test.elsewhere"))))
        }
    }

    @Test
    fun `a guess is never picked by itself, but can be picked by the player`() {
        assertEquals(listOf("guess"), (choose(packages = arrayOf("test.guess")) as ChoiceResult.AskFirst).options.map { it.ref })
        assertEquals("guess" to ChosenBy.System, ref(choose(EmulatorChoices().withSystem("alpha", "guess"), packages = arrayOf("test.guess"))))
    }

    @Test
    fun `nothing installed is said as such`() {
        listOf(choose(), choose(packages = arrayOf("test.elsewhere"))).forEach { result ->
            val none = result as ChoiceResult.None
            assertEquals(LaunchProblem.NotInstalled to null, none.problem to none.option)
            assertEquals(emptyList<EmulatorOption>(), none.others)
            assertEquals("a guess is named last", listOf("one", "two", "guess"), none.missing.map { it.ref })
        }
        assertEquals("two", (choose(preferred = listOf("two")) as ChoiceResult.None).missing.first().ref)
    }

    @Test
    fun `choices survive being saved`() {
        val choices = EmulatorChoices().withSystem("alpha", "home:c1").withGame("g", "one")
        val json = LoftJson.encodeToString(EmulatorChoices.serializer(), choices)
        assertEquals(choices, LoftJson.decodeFromString(EmulatorChoices.serializer(), json))
        assertEquals(EmulatorChoices(), LoftJson.decodeFromString(EmulatorChoices.serializer(), "{}"))
    }
}
