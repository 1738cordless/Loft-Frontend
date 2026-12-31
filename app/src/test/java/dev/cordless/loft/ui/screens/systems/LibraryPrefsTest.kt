package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.core.launch.LaunchDecision
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.core.launch.LaunchScreen
import dev.cordless.loft.core.settings.LoftJson
import dev.cordless.loft.data.catalog.PlayOn
import dev.cordless.loft.data.catalog.SystemMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryPrefsTest {
    private fun read(text: String) = LoftJson.decodeFromString(LibraryPrefs.serializer(), text)

    @Test
    fun `everything survives being saved and read again`() {
        val prefs = LibraryPrefs(sort = SystemSort.Name).with("psx") {
            SystemPrefs(
                ShelfLook(LibraryView.Grid, size = 2, gap = CoverGap.Wide, titles = false),
                GameSort.FavouritesFirst, setOf("psx/1"), ArtworkChoice(setOf(ArtKind.Logo), missingOnly = false), PlatformScreen.Bottom,
                cover = "a.png", hue = 3, mark = SystemMark.Handheld,
            )
        }
        assertEquals(prefs, read(LoftJson.encodeToString(LibraryPrefs.serializer(), prefs)))
    }

    @Test
    fun `saved playOn wire names stay backwards-compatible`() {
        val prefs = read(
            """{"perSystem":{"nes":{"playOn":"top"},"gba":{"playOn":"bottom"},"nds":{"playOn":"emulator"},"snes":{"playOn":"ask"}}}""",
        )
        assertEquals(PlatformScreen.Top, prefs.of("nes").playOn)
        assertEquals(PlatformScreen.Bottom, prefs.of("gba").playOn)
        assertEquals(PlatformScreen.Emulator, prefs.of("nds").playOn)
        assertEquals(PlatformScreen.Ask, prefs.of("snes").playOn)
        assertNull(prefs.of("psx").playOn)
    }

    @Test
    fun `an empty file and choices from a newer version fall back to the usual ones`() {
        assertEquals(LibraryPrefs(), read("{}"))
        val prefs = read("""{"sort":"Weekday","perSystem":{"psx":{"look":{"view":"Spiral","size":99}}}}""")
        assertEquals(SystemSort.Maker, prefs.sort)
        assertEquals("an unknown view counts as not chosen", LibraryView.Grid, prefs.viewOf("psx"))
        assertEquals(1f, prefs.of("psx").look.sizeFraction, 0f)
    }

    @Test
    fun `changing one system leaves the others alone`() {
        val prefs = LibraryPrefs().with("psx") { it.copy(sort = GameSort.NameReversed) }
        assertEquals(GameSort.NameReversed, prefs.of("psx").sort)
        assertEquals(SystemPrefs(), prefs.of("nes"))
    }

    @Test
    fun `platforms start in a row and games in a grid, until a view is picked for both`() {
        assertEquals(LibraryView.Carousel, LibraryPrefs().shelfView)
        assertEquals(LibraryView.Grid, LibraryPrefs().viewOf("psx"))
        for (view in LibraryView.entries) assertEquals(view, LibraryPrefs(shelf = ShelfLook(view = view)).viewOf("psx"))
    }

    @Test
    fun `a system follows the cross until the player picks a view for it`() {
        val prefs = LibraryPrefs(shelf = ShelfLook(view = LibraryView.Cross))
        assertEquals(LibraryView.Cross, prefs.viewOf("psx"))
        assertEquals(
            LibraryView.Carousel,
            prefs.with("psx") { it.copy(look = it.look.copy(view = LibraryView.Carousel)) }.viewOf("psx"),
        )
    }

    @Test
    fun `platform launch asks by default on dual screens unless locked or dual-screen console`() {
        assertEquals(
            LaunchDecision.Ask(LaunchScreen.Top),
            decidePlatformLaunch(isDual = true, global = LaunchPreference.Ask, saved = null, catalogDefault = PlayOn.Top),
        )
        assertEquals(
            LaunchDecision.Direct(LaunchScreen.Top),
            decidePlatformLaunch(isDual = true, global = LaunchPreference.Ask, saved = PlatformScreen.Top, catalogDefault = PlayOn.Top),
        )
        assertEquals(
            LaunchDecision.Direct(LaunchScreen.Bottom),
            decidePlatformLaunch(isDual = true, global = LaunchPreference.Ask, saved = PlatformScreen.Bottom, catalogDefault = PlayOn.Top),
        )
        assertEquals(
            LaunchDecision.SystemDefault,
            decidePlatformLaunch(isDual = true, global = LaunchPreference.Ask, saved = null, catalogDefault = PlayOn.Emulator),
        )
        assertEquals(
            LaunchDecision.Ask(LaunchScreen.Top),
            decidePlatformLaunch(isDual = true, global = LaunchPreference.Top, saved = PlatformScreen.Ask, catalogDefault = PlayOn.Emulator),
        )
        assertEquals(
            LaunchDecision.Direct(LaunchScreen.Top),
            decidePlatformLaunch(isDual = false, global = LaunchPreference.Ask, saved = PlatformScreen.Ask, catalogDefault = PlayOn.Top),
        )
    }
}
