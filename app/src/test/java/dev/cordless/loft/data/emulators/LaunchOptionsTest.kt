package dev.cordless.loft.data.emulators

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchOptionsTest {
    private val set = EmulatorSet(bundled().emulators)
    private val order = listOf("eden", "eden-duo", "prism-native")
    private val all = installed("dev.eden.eden_emulator", "dev.igawa6.edenduo", "dev.nxnative.android.onyx")

    private fun starts(saved: EmulatorChoices, gameId: String, file: String) =
        (chooseEmulator(set, saved, "switch", gameId, file, order, all) as ChoiceResult.Chosen).option.ref

    private fun forGame(saved: EmulatorChoices, file: String, installed: Map<String, InstalledPackage> = all) =
        launchOptionsFor(set, saved, "switch", "g", file, order, installed)

    @Test fun `Switch starts with Eden Duo and one game with Prism`() {
        val saved = EmulatorChoices().withSystem("switch", "eden-duo").withGame("one", "prism-native")
        assertEquals("eden-duo", starts(saved, "other", "Star.nsp"))
        assertEquals("prism-native", starts(saved, "one", "Moon.nsp"))
        assertEquals("a shortcut needs no pick of its own", "prism-native", starts(saved, "third", "Sun [0100AB00CD00E000].nutshell"))
        assertEquals("eden-duo", starts(saved.withGame("one", null), "one", "Moon.nsp"))
    }

    @Test fun `a platform lists what is installed and says what runs by itself`() {
        val options = launchOptionsFor(set, EmulatorChoices(), "switch", order, all)
        assertNull(options.picked)
        assertEquals("eden", options.otherwise?.ref)
        assertEquals(order, options.choices.map { it.option.ref })
        assertTrue(options.choices.all { it.canUse })
        assertEquals("eden-duo", launchOptionsFor(set, EmulatorChoices().withSystem("switch", "eden-duo"), "switch", order, all).picked)
        val none = launchOptionsFor(set, EmulatorChoices(), "switch", order, emptyMap())
        assertNull(none.otherwise)
        assertTrue(none.choices.isEmpty())
    }

    @Test fun `a game says what its platform would use and what can't open it`() {
        val saved = EmulatorChoices().withSystem("switch", "eden-duo")
        val card = forGame(saved, "Star.xci")
        assertNull(card.picked)
        assertEquals("eden-duo", card.otherwise?.ref)
        assertEquals(listOf("eden", "eden-duo"), card.choices.filter { it.canUse }.map { it.option.ref })
        assertFalse(card.choices.single { it.option.ref == "prism-native" }.opensFile)
        val picked = forGame(saved.withGame("g", "prism-native"), "Star.nsp")
        assertEquals("prism-native", picked.picked)
        assertEquals("eden-duo", picked.otherwise?.ref)
    }

    @Test fun `a pick that was uninstalled stays in sight, one the catalog lost does not`() {
        val saved = EmulatorChoices().withGame("g", "prism-native")
        val options = forGame(saved, "Star.nsp", installed("dev.eden.eden_emulator"))
        assertEquals("prism-native", options.picked)
        assertNull(options.choices.single { it.option.ref == "prism-native" }.build)
        assertEquals(listOf("eden", "prism-native"), options.choices.map { it.option.ref })
        assertNull(forGame(EmulatorChoices().withGame("g", "gone"), "Star.nsp").picked)
    }

    @Test fun `a platform can count and clear the picks of its games`() {
        val saved = EmulatorChoices().withSystem("switch", "eden").withGame("a", "prism-native").withGame("b", "eden-duo").withGame("other", "x")
        val games = listOf("a", "b", "c")
        assertEquals(setOf("a", "b"), saved.ownPicks(games))
        val cleared = saved.withoutGames(games)
        assertEquals(mapOf("other" to "x"), cleared.perGame)
        assertEquals("eden", cleared.perSystem["switch"])
        assertSame(cleared, cleared.withoutGames(games))
    }
}
