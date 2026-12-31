package dev.cordless.loft.ui.screens.androidapps

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.core.settings.LoftJson
import dev.cordless.loft.data.catalog.InstalledKind
import dev.cordless.loft.data.catalog.SystemDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AndroidLibraryTest {
    private fun entry(pkg: String, activity: String = "Main", game: Boolean = false) =
        InstalledApp(AppRef(pkg, activity, "Same label"), kind = "Jeux", isGame = game)

    private val player = entry("example.player", game = true)
    private val alternate = entry("example.player", "Other", game = true)
    private val games = entry("example.game", game = true)
    private val utility = entry("example.player.extra")
    private val catalog = setOf(player.ref.packageName)
    private val all = listOf(player, games, alternate, utility)

    @Test fun exactCatalogPackageWinsOverGameFlagAndLabelsAreNotEvidence() {
        val groups = AppChoices().group(all, catalog)
        assertEquals(listOf(player, alternate), groups[AppGroup.Emulators])
        assertEquals(listOf(games), groups[AppGroup.Games])
        assertEquals(listOf(utility), groups[AppGroup.Apps])
    }

    @Test fun editsSurviveSerializationAndResetOnlyTheChosenLauncher() {
        val saved = AppChoices().edit(player.key) { it.copy(group = AppGroup.Apps) }
            .edit(player.key) { it.copy(screen = LaunchPreference.Bottom) }
            .edit(alternate.key) { it.copy(group = AppGroup.Games) }
        val codec = AppChoices.serializer()
        val restored = LoftJson.decodeFromString(codec, LoftJson.encodeToString(codec, saved))
        assertEquals(listOf(player, utility), restored.group(all, catalog)[AppGroup.Apps])
        val auto = restored.edit(player.key) { it.copy(group = null) }
        assertEquals(LaunchPreference.Bottom, auto[player.key].screen)
        assertEquals(listOf(player), auto.group(all, catalog)[AppGroup.Emulators])
        assertEquals(listOf(player, games, alternate), auto.group(all, emptySet())[AppGroup.Games])
        assertEquals(AppChoices().edit(alternate.key) { it.copy(group = AppGroup.Games) },
            auto.edit(player.key) { AppChoice() })
    }

    private fun system(id: String, stores: List<String> = emptyList(), installed: InstalledKind? = null) =
        SystemDef(id, id, id, listOf(id), listOf("app"), 1f, appFiles = true, appInstallers = stores, installedApps = installed)

    private val systems = listOf(system("store", stores = listOf("store.portal")), system("all", installed = InstalledKind.Games), system("apps"))

    private fun listed(vararg apps: InstalledApp, choices: AppChoices = AppChoices()) =
        appGames(systems, apps.toList(), choices, catalog, "dev.loft.dev").map { it.systemId to it.ref.packageName }

    @Test fun onlyGamesAreListedAndNeverAnEmulatorOrLoft() {
        assertEquals(listOf("all" to "example.game"), listed(player, games, utility, entry("dev.loft", game = true), entry("dev.loft.dev", game = true)))
        val chosen = AppChoices().edit(utility.key) { it.copy(group = AppGroup.Games) }.edit(games.key) { it.copy(group = AppGroup.Apps) }
            .edit(player.key) { it.copy(group = AppGroup.Games) }
        assertEquals("the player's word counts, except for emulators", listOf("all" to "example.player.extra"), listed(player, games, utility, choices = chosen))
        assertEquals(emptyList<Any>(), appGames(systems.take(1), all, AppChoices(), emptySet(), "dev.loft"))
    }

    @Test fun gamesFromAStoreGoToThatStoreAndAreNotListedTwice() {
        val sold = entry("example.sold", game = true).copy(installer = "store.portal")
        val plain = entry("example.plain").copy(installer = "store.portal")
        val portal = entry("store.portal").copy(installer = "store.portal")
        assertEquals(listOf("store" to "example.sold", "store" to "example.plain"), listed(sold, plain, portal))
        assertEquals(listOf("store" to "example.sold"), listed(sold, plain, choices = AppChoices().edit(plain.key) { it.copy(group = AppGroup.Apps) }))
    }

    @Test fun cursorSurvivesReorderAndFallsBackToNearestSlotOnRemoval() {
        val cursor = AppCursor(alternate.key, 2)
        assertEquals(0, cursor.index(listOf(alternate, player)))
        assertEquals(1, cursor.index(listOf(player, utility)))
        assertEquals(-1, cursor.index(emptyList()))
        assertEquals(0, AppCursor().index(all))
    }

    @Test fun downEntersShortRowThenYieldsToDockAndNeverWrapsSides() {
        assertEquals(5, gridStep(3, 6, 4, PadAction.Down))
        assertEquals(1, gridStep(5, 6, 4, PadAction.Up))
        assertNull(gridStep(5, 6, 4, PadAction.Down))
        assertNull(gridStep(3, 6, 4, PadAction.Right))
        assertNull(gridStep(4, 6, 4, PadAction.Left))
        assertNull(gridStep(-1, 0, 4, PadAction.Down))
        assertNull(gridStep(1, 3, 3, PadAction.Down))
    }
}
