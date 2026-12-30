package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.core.settings.LoftJson
import dev.cordless.loft.data.catalog.PlayOn
import dev.cordless.loft.data.catalog.SystemMark
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryPrefsTest {
    private fun read(text: String) = LoftJson.decodeFromString(LibraryPrefs.serializer(), text)

    @Test
    fun `everything survives being saved and read again`() {
        val prefs = LibraryPrefs(sort = SystemSort.Name).with("psx") {
            SystemPrefs(
                ShelfLook(LibraryView.Grid, size = 2, gap = CoverGap.Wide, titles = false),
                GameSort.FavouritesFirst, setOf("psx/1"), ArtworkChoice(setOf(ArtKind.Logo), missingOnly = false), PlayOn.Bottom,
                cover = "a.png", hue = 3, mark = SystemMark.Handheld,
            )
        }
        assertEquals(prefs, read(LoftJson.encodeToString(LibraryPrefs.serializer(), prefs)))
    }

    @Test
    fun `an empty file and choices from a newer version fall back to the usual ones`() {
        assertEquals(LibraryPrefs(), read("{}"))
        val prefs = read("""{"sort":"Weekday","perSystem":{"psx":{"look":{"view":"Spiral","size":99}}}}""")
        assertEquals(SystemSort.Maker, prefs.sort)
        assertEquals(LibraryView.Carousel, prefs.viewOf("psx"))
        assertEquals(1f, prefs.of("psx").look.sizeFraction, 0f)
    }

    @Test
    fun `changing one system leaves the others alone`() {
        val prefs = LibraryPrefs().with("psx") { it.copy(sort = GameSort.NameReversed) }
        assertEquals(GameSort.NameReversed, prefs.of("psx").sort)
        assertEquals(SystemPrefs(), prefs.of("nes"))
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
}
