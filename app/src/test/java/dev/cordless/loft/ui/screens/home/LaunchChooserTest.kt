package dev.cordless.loft.ui.screens.home

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.launch.LaunchScreen
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchChooserTest {
    private val face = SheetFace(text("RetroArch"), text("Which screen?"))

    @Test
    fun `D-pad up and down move between Top and Bottom and stop at the edges`() {
        val menu = LaunchChooser.menu(face, close = {}, onPick = { PadResult.Launched })
        assertEquals(LaunchChooser.TOP, menu.list.focused?.id)
        assertEquals(PadResult.Edge, menu.list.onPad(PadEvent(PadAction.Up)))
        assertEquals(LaunchChooser.TOP, menu.list.focused?.id)

        assertEquals(PadResult.Moved, menu.list.onPad(PadEvent(PadAction.Down)))
        assertEquals(LaunchChooser.BOTTOM, menu.list.focused?.id)
        assertEquals(PadResult.Edge, menu.list.onPad(PadEvent(PadAction.Down)))

        assertEquals(PadResult.Moved, menu.list.onPad(PadEvent(PadAction.Up)))
        assertEquals(LaunchChooser.TOP, menu.list.focused?.id)
    }

    @Test
    fun `defaultScreen sets the initial focus`() {
        val menu = LaunchChooser.menu(
            face,
            defaultScreen = LaunchScreen.Bottom,
            close = {},
            onPick = { PadResult.Launched },
        )
        assertEquals(LaunchChooser.BOTTOM, menu.list.focused?.id)
    }

    @Test
    fun `A picks the focused screen, closes the sheet and never triggers cancel`() {
        var closed = 0
        var cancelled = 0
        var picked: LaunchScreen? = null
        val menu = LaunchChooser.menu(
            face,
            close = { closed++ },
            onPick = { picked = it; PadResult.Launched },
            onCancel = { cancelled++ },
        )
        assertEquals(PadResult.Moved, menu.list.onPad(PadEvent(PadAction.Down)))
        assertEquals(PadResult.Launched, menu.list.onPad(PadEvent(PadAction.Open)))
        // Simulates LoftSession.closeMenu() running menu.onClosed() after the pick callback.
        menu.onClosed()

        assertEquals(LaunchScreen.Bottom, picked)
        assertEquals(1, closed)
        assertEquals(0, cancelled)
    }

    @Test
    fun `B and sideways presses never launch, and dismissing fires cancel`() {
        var picked: LaunchScreen? = null
        var cancelled = false
        val menu = LaunchChooser.menu(
            face,
            close = {},
            onPick = { picked = it; PadResult.Launched },
            onCancel = { cancelled = true },
        )
        assertEquals(PadResult.Ignored, menu.list.onPad(PadEvent(PadAction.Left)))
        assertEquals(PadResult.Ignored, menu.list.onPad(PadEvent(PadAction.Right)))
        // LoftSession catches Ignored on Back and closes the menu.
        assertEquals(PadResult.Ignored, menu.list.onPad(PadEvent(PadAction.Back)))
        assertNull(picked)
        assertFalse(cancelled)

        menu.onClosed()
        assertTrue(cancelled)
        assertNull(picked)
    }

    @Test
    fun `tapping a row directly launches on that screen`() {
        var picked: LaunchScreen? = null
        val menu = LaunchChooser.menu(
            face,
            close = {},
            onPick = { picked = it; PadResult.Launched },
        )
        assertEquals(PadResult.Launched, menu.list.activate(1))
        assertEquals(LaunchScreen.Bottom, picked)
        assertEquals(PadResult.Launched, menu.list.activate(0))
        assertEquals(LaunchScreen.Top, picked)
    }
}
