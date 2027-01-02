package dev.cordless.loft.core.input

import android.view.KeyEvent
import dev.cordless.loft.core.settings.GlyphStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PadActionTest {
    @Test fun `Nintendo letter reports keep Y for swap and X for details`() {
        assertEquals(PadAction.Favourite, padActionFor(KeyEvent.KEYCODE_BUTTON_Y, GlyphStyle.Nintendo, nintendoLetters = true))
        assertEquals(PadAction.Options, padActionFor(KeyEvent.KEYCODE_BUTTON_X, GlyphStyle.Nintendo, nintendoLetters = true))
        assertEquals(PadAction.Open, padActionFor(KeyEvent.KEYCODE_BUTTON_A, GlyphStyle.Nintendo))
        assertEquals(PadAction.Back, padActionFor(KeyEvent.KEYCODE_BUTTON_B, GlyphStyle.Nintendo))
    }

    @Test
    fun `controller buttons follow the control map`() {
        val map = mapOf(
            KeyEvent.KEYCODE_DPAD_UP to PadAction.Up,
            KeyEvent.KEYCODE_DPAD_DOWN to PadAction.Down,
            KeyEvent.KEYCODE_DPAD_LEFT to PadAction.Left,
            KeyEvent.KEYCODE_DPAD_RIGHT to PadAction.Right,
            KeyEvent.KEYCODE_BUTTON_A to PadAction.Open,
            KeyEvent.KEYCODE_BUTTON_B to PadAction.Back,
            KeyEvent.KEYCODE_BUTTON_Y to PadAction.Options,
            KeyEvent.KEYCODE_BUTTON_X to PadAction.Favourite,
            KeyEvent.KEYCODE_BUTTON_L1 to PadAction.PrevTab,
            KeyEvent.KEYCODE_BUTTON_R1 to PadAction.NextTab,
            KeyEvent.KEYCODE_BUTTON_L2 to PadAction.PrevPage,
            KeyEvent.KEYCODE_BUTTON_R2 to PadAction.NextPage,
            KeyEvent.KEYCODE_BUTTON_START to PadAction.Menu,
            KeyEvent.KEYCODE_BUTTON_SELECT to PadAction.Sort,
        )
        map.forEach { (key, action) -> assertEquals(action, padActionFor(key)) }
    }

    @Test
    fun `a keyboard can do the basics`() {
        assertEquals(PadAction.Open, padActionFor(KeyEvent.KEYCODE_ENTER))
        assertEquals(PadAction.Back, padActionFor(KeyEvent.KEYCODE_ESCAPE))
    }

    @Test
    fun `system keys are left to Android`() {
        listOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN)
            .forEach { assertNull(padActionFor(it)) }
    }

    @Test
    fun `only the four ways count as directions`() {
        assertEquals(
            listOf(PadAction.Up, PadAction.Down, PadAction.Left, PadAction.Right), PadAction.entries.filter { it.isDirection },
        )
    }
}
