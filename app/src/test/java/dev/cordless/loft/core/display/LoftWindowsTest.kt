package dev.cordless.loft.core.display

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LoftWindowsTest {
    private val windows = LoftWindows()
    private val pair = ScreenRoles(9, 6)
    private val top = Any()
    private val bottom = Any()

    @Test fun trayStaysOnLowerPanelAfterSwap() {
        windows.started(top, 9)
        windows.started(bottom, 6)
        assertEquals(6, windows.quickDisplay(pair, false))
        assertEquals(6, windows.quickDisplay(ScreenRoles(6, 9), true))
    }

    @Test fun occupiedDisplaysAreNeverTargets() {
        windows.started(top, 9)
        assertEquals(9, windows.quickDisplay(pair, false))
        windows.stopped(top)
        windows.started(bottom, 6)
        assertEquals(6, windows.quickDisplay(pair, false))
        windows.stopped(bottom)
        windows.moved(bottom, 6)
        assertNull(windows.quickDisplay(pair, false))
    }

    @Test fun lateStopDoesNotHideAReplacementWindow() {
        windows.started(top, 9)
        windows.started(bottom, 9)
        windows.stopped(top)
        assertEquals(9, windows.quickDisplay(ScreenRoles(9, null), true))
        windows.moved(bottom, 6)
        assertNull(windows.quickDisplay(ScreenRoles(9, null), false))
        assertEquals(6, windows.quickDisplay(pair, false))
    }
}
