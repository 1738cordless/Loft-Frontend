package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.core.launch.LaunchDecision
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.core.launch.LaunchScreen
import dev.cordless.loft.core.settings.LoftJson
import dev.cordless.loft.data.catalog.PlayOn
import dev.cordless.loft.data.catalog.SystemMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class LibraryPrefsTest {
    @Test fun `marquee and shadow stay on the physical display through a swap`() {
        for (top in listOf(true, false)) {
            assertEquals(top, MarqueeScreen.Top.shows(top, single = false, stage = true))
            assertEquals(top, MarqueeScreen.Top.shows(top, single = false, stage = false))
            assertEquals(!top, MarqueeScreen.Bottom.shows(top, single = false, stage = true))
            assertEquals(!top, MarqueeScreen.Bottom.shows(top, single = false, stage = false))
            assertEquals(true, MarqueeScreen.Both.shows(top, single = false, stage = false))
            assertEquals(false, MarqueeScreen.Off.shows(top, single = false, stage = true))
        }
        for (mode in MarqueeScreen.entries) {
            assertEquals(mode != MarqueeScreen.Off, mode.shows(true, single = true, stage = true))
            assertFalse(mode.shows(true, single = true, stage = false))
        }
    }

    @Test fun `platform and game marquee screens persist independently`() {
        val old = read("""{"shelf":{"marquee":true,"rowLogo":false}}""")
        assertEquals(MarqueeScreen.Top, old.shelf.destination)
        assertEquals(MarqueeScreen.Top, old.of("gc").look.destination)
        val next = old.withEvery { it.copy(marqueeScreen = MarqueeScreen.Bottom, titles = true) }
        val restored = read(LoftJson.encodeToString(LibraryPrefs.serializer(), next))
        assertEquals(MarqueeScreen.Top, restored.shelf.destination)
        assertEquals(MarqueeScreen.Bottom, restored.of("gc").look.destination)
        assertFalse(restored.of("gc").look.browsingLook().titles)
        assertTrue(restored.games.copy(marqueeScreen = MarqueeScreen.Off).browsingLook().titles)
    }

    @Test fun `platform display applies to existing and future game shelves without changing layout`() {
        val saved = read("""{"shelf":{"marqueeScreen":"Top"},"perSystem":{"gc":{"look":{"size":2}}}}""")
        assertEquals(MarqueeScreen.Top, saved.of("gc").look.destination)
        val changed = saved.withMarqueeScreen(MarqueeScreen.Bottom)
        val restored = read(LoftJson.encodeToString(LibraryPrefs.serializer(), changed))
        assertEquals(MarqueeScreen.Bottom, restored.shelf.destination)
        assertEquals(MarqueeScreen.Bottom, restored.of("gc").look.destination)
        assertEquals(MarqueeScreen.Bottom, restored.of("new").look.destination)
        assertEquals(2, restored.of("gc").look.size)
    }

    @Test fun `custom platform order survives JSON without changing the legacy default`() {
        val legacy = read("{}")
        assertEquals(SystemSort.Maker, legacy.sort)
        assertEquals(emptyList<String>(), legacy.platformOrder)
        val custom = legacy.copy(sort = null, platformOrder = listOf("psx", "gc"))
        assertEquals(custom, read(LoftJson.encodeToString(LibraryPrefs.serializer(), custom)))
    }

    @Test fun `carousel statistics apply to every shelf without changing other options`() {
        val prefs = read("{}").with("gc") { it.copy(look = it.look.copy(titles = true)) }
        assertEquals(false, prefs.of("gc").look.showPlaytime)
        val changed = prefs.withEvery { it.copy(showPlaytime = true) }
        val back = read(LoftJson.encodeToString(LibraryPrefs.serializer(), changed))
        assertEquals(true, back.of("gc").look.titles)
        assertEquals(true, back.of("gc").look.showPlaytime)
        assertEquals(true, back.of("psx").look.showPlaytime)
    }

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
    fun `what is set for every platform reaches all of them, and each can still differ`() {
        val own = LibraryPrefs().with("nds") { it.copy(look = it.look.copy(shape = CoverShape.Square, size = 1)) }
        val all = own.withEvery { it.copy(titles = true) }
        assertEquals("one never touched before follows too", true, all.of("snes").look.titles)
        assertEquals(ShelfLook(shape = CoverShape.Square, size = 1, titles = true), all.of("nds").look)
        val after = all.with("snes") { it.copy(sort = GameSort.NameReversed) }
        assertEquals("a platform touched later keeps what was set for all", true, after.of("snes").look.titles)
        val posters = after.withEvery { it.copy(shape = CoverShape.Poster) }
        for (id in listOf("nds", "snes", "psx")) assertEquals(CoverShape.Poster, posters.of(id).look.shape)
    }

    @Test
    fun `a game opens on its own screen, then on that of its platform`() {
        val prefs = LibraryPrefs().with("nds") { it.copy(playOn = PlatformScreen.Emulator) }.withScreen("nds/1", PlatformScreen.Top)
        assertEquals(PlatformScreen.Top, prefs.screenOf("nds", "nds/1"))
        assertEquals(PlatformScreen.Emulator, prefs.screenOf("nds", "nds/2"))
        assertEquals(PlatformScreen.Emulator, prefs.withScreen("nds/1", null).screenOf("nds", "nds/1"))
    }

    @Test
    fun `a cover takes the shape of the real box until the player picks one`() {
        assertEquals(1.38f, CoverShape.Box.aspectFor(1.38f), 0f)
        assertEquals(1f, CoverShape.Square.aspectFor(1.38f), 0f)
        assertEquals(2 / 3f, CoverShape.Poster.aspectFor(1f), 0f)
        assertEquals(CoverShape.Box, ShelfLook().shape)
    }

    @Test
    fun `square art is asked for where a square is nearer than a poster`() {
        assertEquals(listOf(true, true, true, false, false), listOf(1f, 1.38f, 0.9f, 0.71f, 2 / 3f).map(::prefersSquare))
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
