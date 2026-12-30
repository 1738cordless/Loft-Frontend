package dev.cordless.loft.ui.shell

import android.view.Display
import android.view.KeyEvent
import dev.cordless.loft.core.display.ScreenInfo
import dev.cordless.loft.core.display.ScreenRoles
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.input.padActionFor
import dev.cordless.loft.core.settings.GlyphStyle
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.forProfile
import dev.cordless.loft.ui.screens.home.HomeGrid
import dev.cordless.loft.ui.screens.home.gridColumns
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeNavigationTest {
    @Test fun `dock has only the two destinations and settings is secondary`() {
        assertEquals(listOf(Place.Home, Place.Systems), Place.dock)
        assertEquals(false, Place.Settings.inDock)
    }

    @Test fun `Open from Settings leaves the dock for the highlighted tab exactly once`() {
        for (target in Place.dock) {
            var focused = true
            val shown = mutableListOf<Place>()
            val result = leaveDock(PadAction.Open, Place.Settings, target, { focused = false }, shown::add)
            assertEquals(false, focused)
            assertEquals(listOf(target), shown)
            assertEquals(PadResult.TabChanged, result)
        }
    }

    @Test fun `Up and Back from Settings and Open on the current tab only return focus`() {
        for (action in listOf(PadAction.Up, PadAction.Back, PadAction.Open)) {
            val current = if (action == PadAction.Open) Place.Systems else Place.Settings
            var focused = true
            val result = leaveDock(action, current, Place.Systems, { focused = false }) { error("Unexpected tab change") }
            assertEquals(false, focused)
            assertEquals(PadResult.Moved, result)
        }
    }

    @Test fun `nested pages return through Settings without losing the dock or looping`() {
        val settings = emptyList<Place>().opening(Place.Systems, Place.Settings)
        val updates = settings.opening(Place.Settings, Place.Update)
        assertEquals(listOf(Place.Systems, Place.Settings), updates)
        assertEquals(settings, updates.opening(Place.Update, Place.Settings))
        assertEquals(emptyList<Place>(), updates.opening(Place.Update, Place.Home))
    }

    @Test fun `controller hints match the button that performs each action`() {
        val keys = mapOf(
            PadButton.A to KeyEvent.KEYCODE_BUTTON_A, PadButton.B to KeyEvent.KEYCODE_BUTTON_B,
            PadButton.X to KeyEvent.KEYCODE_BUTTON_X, PadButton.Y to KeyEvent.KEYCODE_BUTTON_Y,
        )
        for (style in GlyphStyle.entries) {
            val open = if (style == GlyphStyle.Nintendo) PadButton.B else PadButton.A
            assertEquals(open, PadButton.A.forProfile(style))
            assertEquals(PadAction.Open, padActionFor(keys.getValue(open), style))
            assertEquals(PadAction.Back, padActionFor(keys.getValue(PadButton.B.forProfile(style)), style))
            assertEquals(PadButton.Y, PadButton.Y.forProfile(style))
            assertEquals(PadAction.Options, padActionFor(KeyEvent.KEYCODE_BUTTON_X, style))
            assertEquals(PadAction.Open, padActionFor(KeyEvent.KEYCODE_ENTER, style))
            assertEquals(PadAction.Back, padActionFor(KeyEvent.KEYCODE_ESCAPE, style))
            val y = padActionFor(KeyEvent.KEYCODE_BUTTON_Y, style)!!
            assertEquals(PadAction.Swap, Place.Home.route(y))
            assertEquals(PadAction.Favourite, Place.Systems.route(y))
        }
    }

    @Test fun `handheld shape rather than display number determines grid navigation`() {
        val square = ScreenInfo(
            id = 7, name = "Square", widthPx = 1080, heightPx = 1080, densityDpi = 320, xDpi = 320f, yDpi = 320f,
            refreshRate = 60f, rotation = 0, flags = 0, state = Display.STATE_ON, isExternal = false,
        )
        val screens = listOf(square.copy(id = 0, name = "Wide", widthPx = 1920), square)
        val small = gridColumns(ScreenRoles(stageId = 0, handsId = 7), screens)
        val wide = gridColumns(ScreenRoles(stageId = 7, handsId = 0), screens)
        assertEquals(4, small)
        assertEquals(6, wide)
        assertEquals(4, gridColumns(ScreenRoles(stageId = 7, handsId = null), screens))
        assertEquals(6, gridColumns(ScreenRoles(stageId = 0, handsId = null), screens))
        assertEquals(4, HomeGrid.columns(1240, 1080))
        assertEquals(4, HomeGrid.columns(1440, 1080))
        val grid = HomeGrid { error("A screen swap cannot save a layout") }
        grid.focus(5)
        grid.step(PadAction.Down, wide)
        assertEquals(11, grid.cursor)
        grid.step(PadAction.Up, small)
        assertEquals(7, grid.cursor)
        assertEquals(0, grid.page)
    }
}
