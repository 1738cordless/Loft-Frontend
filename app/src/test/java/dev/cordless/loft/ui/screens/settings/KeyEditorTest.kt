package dev.cordless.loft.ui.screens.settings

import android.view.KeyEvent
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.settings.GlyphStyle
import dev.cordless.loft.core.settings.LoftSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeyEditorTest {
    private val nintendo = LoftSettings(glyphs = GlyphStyle.Nintendo, nintendoLetters = true)

    @Test fun pasteOnlyUsesTheActiveOptionsButton() {
        assertEquals(PadAction.Options, keyEditorAction(KeyEvent.KEYCODE_BUTTON_X, nintendo))
        assertNull(keyEditorAction(KeyEvent.KEYCODE_BUTTON_Y, nintendo))
        for (settings in listOf(nintendo.copy(nintendoLetters = false), nintendo.copy(glyphs = GlyphStyle.Xbox))) {
            assertEquals(PadAction.Options, keyEditorAction(KeyEvent.KEYCODE_BUTTON_Y, settings))
            assertNull(keyEditorAction(KeyEvent.KEYCODE_BUTTON_X, settings))
        }
    }

    @Test fun keepsConfirmAndCancelButLeavesTypingAndEnterToTheField() {
        assertEquals(PadAction.Open, keyEditorAction(KeyEvent.KEYCODE_BUTTON_A, nintendo))
        assertEquals(PadAction.Back, keyEditorAction(KeyEvent.KEYCODE_BUTTON_B, nintendo))
        assertEquals(PadAction.Open, keyEditorAction(KeyEvent.KEYCODE_DPAD_CENTER, nintendo))
        assertEquals(PadAction.Back, keyEditorAction(KeyEvent.KEYCODE_ESCAPE, nintendo))
        for (key in listOf(KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_Y, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_ENTER)) {
            assertNull(keyEditorAction(key, nintendo))
        }
    }
}