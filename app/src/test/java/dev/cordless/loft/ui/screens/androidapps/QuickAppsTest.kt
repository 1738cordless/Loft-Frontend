package dev.cordless.loft.ui.screens.androidapps

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.LaunchOutcome
import dev.cordless.loft.data.androidapps.QuickAppPrefs
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickAppsTest {
    private fun tray() = MenuSpec(text("Apps")) { emptyList() }
    private val apps = List(8) { InstalledApp(AppRef("pkg", "Activity$it", "App"), null) }

    @Test fun skipsEmptyRecentAndReachesTheShortLastRowWithoutSidewaysWrap() {
        val grid = QuickGrid(QuickAppPrefs().resolve(apps), columns = 6)
        val lastPin = QuickCell(QuickSection.Pins, 3)
        val top = grid.step(lastPin, PadAction.Down)!!
        assertEquals(QuickSection.All, top.section)
        assertEquals(lastPin, grid.step(top, PadAction.Up))
        val bottom = grid.step(top, PadAction.Down)!!
        assertEquals(QuickCell(QuickSection.All, 7), bottom)
        assertNull(grid.step(bottom, PadAction.Down))
        assertNull(grid.step(bottom, PadAction.Right))
    }

    @Test fun recentIsOneRowAndPickerCanOnlySelectFromAllApps() {
        val prefs = apps.fold(QuickAppPrefs()) { saved, app -> saved.record(app.ref, LaunchOutcome.Started) }
        val grid = QuickGrid(prefs.resolve(apps), columns = 5)
        assertEquals(5, grid.recent.size)
        val recent = grid.step(QuickCell(), PadAction.Down)!!
        assertEquals(QuickSection.Recent, recent.section)
        assertEquals(apps.last(), grid.item(recent))
        val picker = QuickGrid(prefs.resolve(apps), columns = 5, picking = true)
        assertEquals(0, picker.rowOf(QuickCell(QuickSection.All, 0)))
        assertNull(picker.step(QuickCell(QuickSection.All, 0), PadAction.Up))
        assertEquals(QuickCell(QuickSection.All, 5), picker.step(QuickCell(QuickSection.All, 0), PadAction.Down))
    }

    @Test fun everySlotAndEveryAppCanBeReachedOnCompactAndWideTrays() {
        for (columns in 3..8) {
            val grid = QuickGrid(QuickAppPrefs().resolve(apps), columns)
            val visited = mutableSetOf<QuickCell>()
            val pending = ArrayDeque(listOf(QuickCell()))
            while (pending.isNotEmpty()) {
                val cell = pending.removeFirst()
                if (visited.add(cell)) PadAction.entries.filter { it.isDirection }.mapNotNullTo(pending) { grid.step(cell, it) }
            }
            assertEquals(4 + apps.size, visited.size)
            assertEquals(apps.toSet(), visited.mapNotNull(grid::item).toSet())
        }
    }

    @Test fun gestureCannotFollowAnAppOrTransferToItsReplacement() {
        val prefs = QuickAppPrefs()
        val grid = QuickGrid(prefs.resolve(apps), 4)
        val reordered = QuickGrid(prefs.resolve(apps.reversed()), 4)
        val cell = QuickCell(QuickSection.All, 0)
        val down = grid.touchKey(cell, null)
        assertNotEquals(down, reordered.touchKey(cell, null))
        assertNotEquals(down, reordered.touchKey(cell.copy(index = apps.lastIndex), null))
        assertEquals(down, QuickGrid(prefs.resolve(apps.dropLast(1)), 4).touchKey(cell, null))
    }

    @Test fun emptySlotsPinChangesAndPickerDestinationsHaveDistinctTouches() {
        val prefs = QuickAppPrefs()
        val grid = QuickGrid(prefs.resolve(apps), 4)
        val pin = QuickCell()
        val filled = QuickGrid(prefs.pin(0, apps.first().key).resolve(apps), 4)
        assertNotEquals(grid.touchKey(pin, null), grid.touchKey(pin.copy(index = 1), null))
        assertNotEquals(grid.touchKey(pin, null), filled.touchKey(pin, null))
        val cell = QuickCell(QuickSection.All, 0)
        val picker = QuickGrid(grid.apps, 4, picking = true)
        assertNotEquals(filled.touchKey(pin, null), filled.touchKey(cell, null))
        assertNotEquals(grid.touchKey(cell, null), picker.touchKey(cell, 0))
        assertNotEquals(picker.touchKey(cell, 0), picker.touchKey(cell, 1))
    }

    @Test fun backCanDismissWhileWaitingForOpenRelease() {
        val page = tray()
        assertTrue(page.acceptsQuickInput(page, open = true, launching = true, PadAction.Back))
        assertFalse(page.acceptsQuickInput(page, open = true, launching = true, PadAction.Open))
        assertFalse(page.acceptsQuickInput(page, open = true, launching = true, PadAction.Right))
    }

    @Test fun closingOrReplacedPageCannotForwardTapsOrLongPresses() {
        val page = tray()
        for (action in listOf(PadAction.Open, PadAction.Options)) {
            assertTrue(page.acceptsQuickInput(page, true, false, action))
            assertFalse(page.acceptsQuickInput(page, false, false, action))
            assertFalse(page.acceptsQuickInput(tray(), true, false, action))
            assertFalse(page.acceptsQuickInput(null, false, false, action))
        }
    }
}
