package dev.cordless.loft.ui.shell

import android.provider.Settings
import android.view.Display
import android.view.KeyEvent
import dev.cordless.loft.core.display.ScreenInfo
import dev.cordless.loft.core.display.ScreenRoles
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadAction.Up
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.input.padActionFor
import dev.cordless.loft.core.settings.GlyphStyle
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.forProfile
import dev.cordless.loft.ui.screens.home.HomeGrid
import dev.cordless.loft.ui.screens.home.gridColumns
import dev.cordless.loft.ui.screens.systems.step
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeNavigationTest {
    @Test fun `dock has exactly three destinations without setup or settings`() {
        assertEquals(listOf(Place.Home, Place.Systems, Place.Android), Place.dock)
        assertEquals(false, Place.Setup.inDock)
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

    @Test fun `printed letters change but Android button positions keep their actions`() {
        val positions = listOf(PadButton.A, PadButton.B, PadButton.X, PadButton.Y)
        assertEquals(listOf(PadButton.B, PadButton.A, PadButton.Y, PadButton.X),
            positions.map { it.forProfile(GlyphStyle.Nintendo) })
        assertEquals(positions, positions.map { it.forProfile(GlyphStyle.Xbox) })
    }

    @Test fun `both profiles use the same Android keys including Home swap`() {
        for (style in GlyphStyle.entries) {
            assertEquals(PadAction.Open, padActionFor(96, style))
            assertEquals(PadAction.Back, padActionFor(97, style))
            assertEquals(PadAction.Options, padActionFor(99, style))
            assertEquals(null, padActionFor(KeyEvent.KEYCODE_BACK, style))
            assertEquals(PadAction.Open, padActionFor(KeyEvent.KEYCODE_ENTER, style))
            assertEquals(PadAction.Back, padActionFor(KeyEvent.KEYCODE_ESCAPE, style))
            val y = padActionFor(100, style)!!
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
        assertEquals(10, wide)
        assertEquals(4, gridColumns(ScreenRoles(stageId = 7, handsId = null), screens))
        assertEquals(10, gridColumns(ScreenRoles(stageId = 0, handsId = null), screens))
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
