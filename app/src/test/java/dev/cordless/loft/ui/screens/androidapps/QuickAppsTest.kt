package dev.cordless.loft.ui.screens.androidapps

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.text
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickAppsTest {
    private fun tray() = MenuSpec(text("Apps")) { emptyList() }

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
