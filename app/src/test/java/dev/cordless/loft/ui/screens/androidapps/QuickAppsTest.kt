package dev.cordless.loft.ui.screens.androidapps

import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.LaunchOutcome
import dev.cordless.loft.data.androidapps.QuickAppPrefs
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.theme.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickAppsTest {
    private fun tray() = MenuSpec(text("Apps")) { emptyList() }
    private val apps = List(8) { InstalledApp(AppRef("pkg", "Activity$it", "App"), null) }

    @Test fun cancellingLaunchKeepsTheVisiblePinsAndDoesNotMoveThePinPicker() {
        val grid = QuickGrid(QuickAppPrefs().resolve(apps), columns = 6)
        val scroll = QuickScroll()
        scroll.save(grid, 0, 14)
        assertEquals(0 to 14, scroll.start(grid, 1))
        val picker = QuickGrid(grid.apps, columns = 6, picking = true)
        assertEquals(1 to 0, scroll.start(picker, 1))
        scroll.save(picker, 1, 10)
        assertEquals(0 to 14, scroll.start(grid, 1))
        assertEquals(2 to 0, scroll.start(QuickGrid(grid.apps, columns = 4), 2))
    }

    @Test fun onlyRecentAndAllAppsGainIconRoomInsideTheSameTile() {
        assertEquals(Size.frame, QuickSection.Pins.iconFrame)
        val frame = QuickSection.Recent.iconFrame
        assertEquals(frame, QuickSection.All.iconFrame)
        assertTrue(frame < Size.frame)
        assertTrue(frame >= Size.frame / 2)
    }

    @Test fun sixPinsKeepTouchSizeOnCompactPanelsAndLeaveRoomForRecentOnShortOnes() {
        assertEquals(48.dp, quickSlotSize(width = 328.dp, room = 184.dp, side = 56.dp, heading = 28.dp))
        assertEquals(62.dp, quickSlotSize(width = 568.dp, room = 170.dp, side = 56.dp, heading = 28.dp))
        assertEquals(80.dp, quickSlotSize(width = 540.dp, room = 300.dp, side = 56.dp, heading = 28.dp))
    }

    @Test fun emptyRecentStillHasItsOwnLineButNeverTakesFocus() {
        val grid = QuickGrid(QuickAppPrefs().resolve(apps), columns = 6)
        assertEquals(listOf(QuickSection.Pins, QuickSection.Recent, QuickSection.All), grid.rows.take(3).map { it.section })
        assertEquals(0, grid.rows[1].count)
        val firstApp = QuickCell(QuickSection.All, 0)
        assertEquals(2, grid.rowOf(firstApp))
        assertEquals(firstApp, grid.step(QuickCell(), PadAction.NextPage))
        assertEquals(QuickCell(), grid.step(firstApp, PadAction.PrevPage))
        assertNull(QuickGrid(QuickAppPrefs().resolve(emptyList()), 6).step(QuickCell(), PadAction.Down))
    }

    @Test fun skipsEmptyRecentAndReachesTheShortLastRowWithoutSidewaysWrap() {
        val grid = QuickGrid(QuickAppPrefs().resolve(apps), columns = 6)
        val lastPin = QuickCell(QuickSection.Pins, 5)
        assertNull(grid.step(lastPin, PadAction.Right))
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
            assertEquals(6 + apps.size, visited.size)
            assertEquals(apps.toSet(), visited.mapNotNull(grid::item).toSet())
        }
    }

    @Test fun revealMovesOnlyToTheNearEdgeEvenOnReversalOrAnUncomposedRow() {
        val sizes = QuickRowSizes(slot = 80, side = 56, heading = 28, gap = 12)
        val grid = QuickGrid(QuickAppPrefs().resolve(apps), columns = 3)
        val rows = grid.rows
        assertEquals(44, sizes.distance(rows, first = 0, offset = 0, target = 2, room = 184))
        assertEquals(0, sizes.distance(rows, first = 0, offset = -52, target = 2, room = 184))
        assertEquals(60, sizes.distance(rows, first = 0, offset = -52, target = 3, room = 184))
        assertEquals(-118, sizes.distance(rows, first = 3, offset = -10, target = 2, room = 184))
        assertEquals(-144, sizes.distance(rows, first = 2, offset = -12, target = 0, room = 184))
        val prefs = QuickAppPrefs().record(apps.first().ref, LaunchOutcome.Started)
        val populated = QuickGrid(prefs.resolve(apps), columns = 3)
        assertEquals(112, sizes.distance(populated.rows, first = 0, offset = 0, target = 2, room = 184))
        val picker = QuickGrid(prefs.resolve(apps), columns = 3, picking = true)
        assertEquals(0, sizes.distance(picker.rows, first = 0, offset = 0, target = 1, room = 184))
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
