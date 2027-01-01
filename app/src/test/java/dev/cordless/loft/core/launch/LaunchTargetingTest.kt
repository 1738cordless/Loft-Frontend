package dev.cordless.loft.core.launch

import dev.cordless.loft.core.display.ScreenRoles
import dev.cordless.loft.core.settings.LoftJson
import dev.cordless.loft.core.settings.LoftSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchTargetingTest {
    @Test
    fun `single-screen devices launch apps directly without asking`() {
        LaunchPreference.entries.forEach { global ->
            (listOf(null) + LaunchPreference.entries).forEach { tile ->
                assertEquals(
                    LaunchDecision.Direct(LaunchScreen.Top),
                    decideAppLaunch(isDual = false, global = global, tileOverride = tile),
                )
            }
        }
    }

    @Test
    fun `dual-screen devices follow the global setting when a tile has no override`() {
        assertEquals(
            LaunchDecision.Ask(LaunchScreen.Top),
            decideAppLaunch(isDual = true, global = LaunchPreference.Ask),
        )
        assertEquals(
            LaunchDecision.Direct(LaunchScreen.Top),
            decideAppLaunch(isDual = true, global = LaunchPreference.Top),
        )
        assertEquals(
            LaunchDecision.Direct(LaunchScreen.Bottom),
            decideAppLaunch(isDual = true, global = LaunchPreference.Bottom),
        )
    }

    @Test
    fun `a tile override beats the global setting on dual-screen devices`() {
        assertEquals(
            LaunchDecision.Direct(LaunchScreen.Bottom),
            decideAppLaunch(isDual = true, global = LaunchPreference.Ask, tileOverride = LaunchPreference.Bottom),
        )
        assertEquals(
            LaunchDecision.Ask(LaunchScreen.Bottom),
            decideAppLaunch(
                isDual = true,
                global = LaunchPreference.Top,
                tileOverride = LaunchPreference.Ask,
                defaultScreen = LaunchScreen.Bottom,
            ),
        )
    }

    @Test
    fun `game launch respects single-screen, emulator-decides, platform locks and global Ask`() {
        assertEquals(
            LaunchDecision.Direct(LaunchScreen.Top),
            decideGameLaunch(isDual = false, global = LaunchPreference.Ask, platformOverride = LaunchPreference.Ask),
        )
        assertEquals(
            LaunchDecision.SystemDefault,
            decideGameLaunch(isDual = true, global = LaunchPreference.Ask, letEmulatorDecide = true),
        )
        assertEquals(
            LaunchDecision.SystemDefault,
            decideGameLaunch(isDual = false, global = LaunchPreference.Top, letEmulatorDecide = true),
        )
        assertEquals(
            LaunchDecision.Ask(LaunchScreen.Top),
            decideGameLaunch(isDual = true, global = LaunchPreference.Ask),
        )
        assertEquals(
            LaunchDecision.Direct(LaunchScreen.Top),
            decideGameLaunch(isDual = true, global = LaunchPreference.Ask, platformOverride = LaunchPreference.Top),
        )
        assertEquals(
            LaunchDecision.Direct(LaunchScreen.Bottom),
            decideGameLaunch(isDual = true, global = LaunchPreference.Top, platformOverride = LaunchPreference.Bottom),
        )
    }

    @Test
    fun `resolveLaunchDisplayId names the real screens, also after a swap, and null for SystemDefault`() {
        val dual = ScreenRoles(stageId = 0, handsId = 2)
        assertEquals(0, resolveLaunchDisplayId(dual, LaunchScreen.Top, isSwapped = false))
        assertEquals(2, resolveLaunchDisplayId(dual, LaunchScreen.Bottom, isSwapped = false))
        assertNull(resolveLaunchDisplayId(dual, null, isSwapped = false))

        val swapped = ScreenRoles(stageId = 2, handsId = 0)
        assertEquals(0, resolveLaunchDisplayId(swapped, LaunchScreen.Top, isSwapped = true))
        assertEquals(2, resolveLaunchDisplayId(swapped, LaunchScreen.Bottom, isSwapped = true))

        val single = ScreenRoles(stageId = 1, handsId = null)
        assertEquals(1, resolveLaunchDisplayId(single, LaunchScreen.Top, isSwapped = false))
        assertEquals(1, resolveLaunchDisplayId(single, LaunchScreen.Bottom, isSwapped = false))
        assertNull(resolveLaunchDisplayId(single, null, isSwapped = false))
    }

    @Test
    fun `shouldKeepSecondScreen keeps the other display alive when covering main or letting Android decide`() {
        assertTrue(shouldKeepSecondScreen(targetDisplayId = 0, mainDisplayId = 0))
        assertFalse(shouldKeepSecondScreen(targetDisplayId = 1, mainDisplayId = 0))
        assertTrue(shouldKeepSecondScreen(targetDisplayId = null, mainDisplayId = 0))
    }

    @Test
    fun `LoftSettings defaults to Ask and survives JSON round-trip and unknown values`() {
        assertEquals(LaunchPreference.Ask, LoftSettings().launchScreen)
        val saved = LoftSettings(launchScreen = LaunchPreference.Bottom)
        val json = LoftJson.encodeToString(LoftSettings.serializer(), saved)
        assertEquals(saved, LoftJson.decodeFromString(LoftSettings.serializer(), json))
        val fallback = LoftJson.decodeFromString(LoftSettings.serializer(), """{"launchScreen":"Sideways"}""")
        assertEquals(LaunchPreference.Ask, fallback.launchScreen)
    }
}
