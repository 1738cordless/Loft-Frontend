package dev.cordless.loft.ui.shell

import android.provider.Settings
import android.view.Display
import android.view.KeyEvent
import dev.cordless.loft.core.display.ScreenInfo
import dev.cordless.loft.core.display.ScreenRoles
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.input.padActionFor
import dev.cordless.loft.core.settings.GlyphStyle
import dev.cordless.loft.core.settings.LoftJson
import dev.cordless.loft.core.settings.LoftSettings
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.forProfile
import dev.cordless.loft.ui.screens.home.HomeGrid
import dev.cordless.loft.ui.screens.home.gridColumns
import dev.cordless.loft.ui.screens.home.homeBack
import dev.cordless.loft.ui.screens.home.picker.PickerState
import dev.cordless.loft.ui.screens.home.shelves.GridLayout
import dev.cordless.loft.ui.screens.home.shelves.HomeLayout
import dev.cordless.loft.ui.screens.home.shelves.HomeState
import dev.cordless.loft.ui.screens.home.shelves.Shelf
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.screens.systems.step
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeNavigationTest {
    private val picker = PickerState(emptyList()) { emptyList() }
    private val grid = HomeGrid(isWidget = { true }) { error("Back cannot save a grid") }
    private val shelves = HomeState({ TileSize.entries }) { error("Back cannot save shelves") }.apply {
        load(HomeLayout(shelves = listOf(Shelf("first"), Shelf("second", tiles = listOf(Tile("clock", "clock"))))))
    }
    private var openings = 0
    private fun back(event: PadEvent = PadEvent(PadAction.Back), closing: Boolean = false) =
        homeBack(event, picker, grid, shelves, closing) { openings++; PadResult.Opened }

    @Test fun `Back opens Quick Apps once without changing the precise Home slot or shelf`() {
        grid.focus(29)
        assertEquals(PadResult.Opened, back())
        assertEquals(29, grid.cursor)
        assertEquals(1, openings)

        grid.load(GridLayout(enabled = false))
        shelves.focusOn("second", "clock")
        val before = shelves.cursor
        assertEquals(PadResult.Opened, back())
        assertEquals(before, shelves.cursor)
        assertEquals(2, openings)
    }

    @Test fun `Back closes Add without opening Quick Apps on dismissal or repeat`() {
        grid.focus(14)
        picker.open("grid", preferApps = true, forGrid = true)
        assertEquals(PadResult.WentBack, back())
        assertEquals(false, picker.isOpen)
        assertEquals(PadResult.Quiet, back(PadEvent(PadAction.Back, isRepeat = true)))
        assertEquals(PadResult.Quiet, back(PadEvent(PadAction.Back, isHold = true)))
        assertEquals(PadResult.Quiet, back(closing = true))
        assertEquals(0, openings)
        assertEquals(14, grid.cursor)
    }

    @Test fun `Back cancels a grid move and a shelf resize before offering Quick Apps`() {
        grid.load(GridLayout(pins = mapOf(14 to Tile("clock", "clock"))))
        grid.focus(14)
        grid.lift()
        assertEquals(true, grid.step(PadAction.Right))
        assertEquals(PadResult.EditOff, back())
        assertEquals(false, grid.moving)
        assertEquals(14, grid.cursor)

        grid.load(GridLayout(enabled = false))
        assertEquals(true, shelves.pickUp("clock"))
        val before = shelves.cursor
        assertEquals(true, shelves.cycleSize(1))
        assertEquals(PadResult.EditOff, back())
        assertEquals(null, shelves.heldId)
        assertEquals(before, shelves.cursor)
        assertEquals(TileSize.Small, shelves.focusedTile?.size)
        assertEquals(0, openings)
    }

    @Test fun `dock has exactly three destinations without setup or settings`() {
        assertEquals(listOf(Place.Home, Place.Systems, Place.Android), Place.dock)
        assertEquals(false, Place.Setup.inDock)
        assertEquals(false, Place.Settings.inDock)
    }

    @Test fun `L and R go to the next place and stop at both ends`() {
        assertEquals(Place.Systems, Place.Home.beside(1))
        assertEquals(Place.Android, Place.Systems.beside(1))
        assertEquals(null, Place.Android.beside(1))
        assertEquals(Place.Home, Place.Systems.beside(-1))
        assertEquals(null, Place.Home.beside(-1))
        assertEquals(null, Place.Settings.beside(1))
    }

    @Test fun `any other button puts the bar away`() {
        for (action in PadAction.entries) {
            assertEquals(action == PadAction.PrevTab || action == PadAction.NextTab, keepsDock(action))
        }
    }

    @Test fun `nested pages return through Settings without losing the dock or looping`() {
        val settings = emptyList<Place>().opening(Place.Systems, Place.Settings)
        val updates = settings.opening(Place.Settings, Place.Update)
        assertEquals(listOf(Place.Systems, Place.Settings), updates)
        assertEquals(settings, updates.opening(Place.Update, Place.Settings))
        assertEquals(emptyList<Place>(), updates.opening(Place.Update, Place.Home))
    }

    @Test fun `printed letters change but Android button positions keep their actions`() {
        val positions = listOf(PadButton.A, PadButton.B, PadButton.X, PadButton.Y)
        assertEquals(listOf(PadButton.B, PadButton.A, PadButton.Y, PadButton.X),
            positions.map { it.forProfile(GlyphStyle.Nintendo) })
        assertEquals(positions, positions.map { it.forProfile(GlyphStyle.Xbox) })
    }

    @Test fun `both profiles support position reports and the left button trades screens`() {
        for (style in GlyphStyle.entries) {
            assertEquals(PadAction.Open, padActionFor(96, style))
            assertEquals(PadAction.Back, padActionFor(97, style))
            assertEquals(PadAction.Options, padActionFor(100, style, nintendoLetters = false))
            assertEquals(null, padActionFor(KeyEvent.KEYCODE_BACK, style))
            assertEquals(PadAction.Open, padActionFor(KeyEvent.KEYCODE_ENTER, style))
            assertEquals(PadAction.Back, padActionFor(KeyEvent.KEYCODE_ESCAPE, style))
            // Android calls the key on the left X, whatever letter is printed on it.
            val y = padActionFor(99, style, nintendoLetters = false)!!
            assertEquals(y, padActionFor(99, style))
            assertEquals(PadAction.Swap, routed(y, inMenu = false, isDual = true))
            assertEquals("in a menu it opens Settings", PadAction.Favourite, routed(y, inMenu = true, isDual = true))
            assertEquals("with one screen there is nothing to trade", PadAction.Favourite, routed(y, inMenu = false, isDual = false))
            assertEquals(PadAction.Open, routed(PadAction.Open, inMenu = false, isDual = true))
        }
    }

    @Test fun `Nintendo on upgrade uses physical X for info and Y for swap without losing setup`() {
        val codec = LoftSettings.serializer()
        for (legacy in listOf(true, false)) {
            val prefs = LoftJson.decodeFromString(codec, """{"nintendoLetters":$legacy,"glyphs":"Nintendo","setupDone":true}""")
            assertEquals(true, prefs.setupDone)
            fun action(code: Int) = routed(padActionFor(code, prefs.glyphs, prefs.nintendoLetters)!!, false, true)
            assertEquals(PadAction.Options, action(KeyEvent.KEYCODE_BUTTON_Y))
            assertEquals(PadAction.Swap, action(KeyEvent.KEYCODE_BUTTON_X))
            val override = prefs.copy(nintendoLetters = true)
            assertEquals(override, LoftJson.decodeFromString(codec, LoftJson.encodeToString(codec, override)))
        }
    }

    @Test fun `a wide display shows two pages of Home and a squarer one shows one`() {
        val square = ScreenInfo(
            id = 7, name = "Square", widthPx = 1080, heightPx = 1080, densityDpi = 320, xDpi = 320f, yDpi = 320f,
            refreshRate = 60f, rotation = 0, flags = 0, state = Display.STATE_ON, isExternal = false,
        )
        val screens = listOf(square.copy(id = 0, name = "Wide", widthPx = 1920), square)
        val small = gridColumns(ScreenRoles(stageId = 0, handsId = 7), screens)
        val wide = gridColumns(ScreenRoles(stageId = 7, handsId = 0), screens)
        assertEquals(4, small)
        assertEquals("after a swap the wide screen has room for two", 8, wide)
        assertEquals(4, gridColumns(ScreenRoles(stageId = 7, handsId = null), screens))
        assertEquals(8, gridColumns(ScreenRoles(stageId = 0, handsId = null), screens))
        assertEquals(4, HomeGrid.columns(1240, 1080))
        assertEquals(4, HomeGrid.columns(1440, 1080))
        val grid = HomeGrid { error("A screen swap cannot save a layout") }
        grid.focus(5)
        grid.step(PadAction.Down)
        assertEquals(9, grid.cursor)
        grid.step(PadAction.Up)
        assertEquals(5, grid.cursor)
        assertEquals(0, grid.page)
    }
}
