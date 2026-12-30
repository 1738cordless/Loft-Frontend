package dev.cordless.loft.ui.shell

import dev.cordless.loft.core.display.ScreenRoles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PaneAssignmentTest {
    @Test
    fun `single screen renders combined pane`() {
        val roles = ScreenRoles(stageId = 0, handsId = null)
        assertEquals(Pane.Both, paneFor(roles, displayId = 0))
    }

    @Test
    fun `dual screen renders distinct stage and hands panes`() {
        val roles = ScreenRoles(stageId = 0, handsId = 4)
        val topPane = paneFor(roles, displayId = 0)
        val bottomPane = paneFor(roles, displayId = 4)
        assertEquals(Pane.Stage, topPane)
        assertEquals(Pane.Hands, bottomPane)
        assertNotEquals(topPane, bottomPane)
    }

    @Test
    fun `swapped dual screen trades stage and hands panes`() {
        val roles = ScreenRoles(stageId = 4, handsId = 0)
        assertEquals(Pane.Hands, paneFor(roles, displayId = 0))
        assertEquals(Pane.Stage, paneFor(roles, displayId = 4))
    }

    @Test
    fun `unrelated display falls back safely to combined pane`() {
        val roles = ScreenRoles(stageId = 0, handsId = 4)
        assertEquals(Pane.Both, paneFor(roles, displayId = 9))
    }
}
