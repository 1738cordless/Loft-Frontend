package dev.cordless.loft.ui.screens.search

import android.view.KeyEvent
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.padActionFor
import dev.cordless.loft.core.settings.GlyphStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyPadTest {
    private fun KeyPad.write(words: String) = words.forEach { type(if (it == ' ') PadKey.Space(1) else PadKey.Letter(it)) }

    @Test
    fun `the command row separates a broad space bar from both shortcuts`() {
        val rows = KeyPad().rows
        assertEquals(listOf(10, 10, 9, 10, 6), rows.map { row -> row.sumOf { it.span } })
        assertEquals(listOf(PadKey.Space(6)), rows.last())
        assertEquals(PadKey.Delete, rows[3].first())
        assertEquals(PadKey.Done, rows[3].last())
        assertEquals("1234567890qwertyuiopasdfghjklzxcvbnm", rows.flatten().filterIsInstance<PadKey.Letter>().joinToString("") { it.char.toString() })
    }

    @Test
    fun `physical left deletes and top submits regardless of printed letters or focus`() {
        val pad = KeyPad(initial = "Ab")
        for (style in listOf(GlyphStyle.Xbox, GlyphStyle.Nintendo)) {
            assertEquals(PadKey.Delete, pad.keyFor(padActionFor(KeyEvent.KEYCODE_BUTTON_X, style, nintendoLetters = false)!!))
            assertEquals(PadKey.Done, pad.keyFor(padActionFor(KeyEvent.KEYCODE_BUTTON_Y, style, nintendoLetters = false)!!))
            assertEquals(PadKey.Letter('q'), pad.keyFor(PadAction.Open))
        }
        assertEquals(PadKey.Delete, pad.keyFor(padActionFor(KeyEvent.KEYCODE_BUTTON_Y, GlyphStyle.Nintendo, nintendoLetters = true)!!))
        assertEquals(PadKey.Done, pad.keyFor(padActionFor(KeyEvent.KEYCODE_BUTTON_X, GlyphStyle.Nintendo, nintendoLetters = true)!!))
    }

    @Test
    fun `each word starts with a capital`() {
        val pad = KeyPad()
        pad.write("sample game")
        assertEquals("Sample Game", pad.text)
    }

    @Test
    fun `there is never a space at the start or two in a row`() {
        val pad = KeyPad()
        assertFalse(pad.type(PadKey.Space(1)))
        pad.write("a ")
        assertFalse(pad.type(PadKey.Space(1)))
        assertEquals("A ", pad.text)
    }

    @Test
    fun `delete says when nothing is left`() {
        val pad = KeyPad(initial = "a")
        assertTrue(pad.type(PadKey.Delete))
        assertFalse(pad.type(PadKey.Delete))
    }

    @Test
    fun `it stops at the longest name`() {
        val pad = KeyPad(longest = 3)
        pad.write("abcd")
        assertEquals("Abc", pad.text)
    }

    @Test
    fun `left and right run around and up and down end`() {
        val pad = KeyPad()
        assertTrue(pad.move(PadAction.Left))
        assertEquals(PadKey.Letter('p'), pad.focused)
        assertTrue(pad.move(PadAction.Up))
        assertEquals(PadKey.Letter('0'), pad.focused)
        assertFalse(pad.move(PadAction.Up))
    }

    @Test
    fun `up after entering the space bar returns to the same letter`() {
        val pad = KeyPad()
        for (letter in 1..7) {
            pad.focus(3, letter)
            pad.move(PadAction.Down)
            assertEquals(PadKey.Space(6), pad.focused)
            assertFalse(pad.move(PadAction.Down))
            pad.move(PadAction.Up)
            assertEquals(letter, pad.key)
        }
    }

    @Test
    fun `outer columns reach both actions and left and right move one key at a time`() {
        val pad = KeyPad()
        repeat(2) { pad.move(PadAction.Down) }
        assertEquals(PadKey.Delete, pad.focused)
        pad.move(PadAction.Right)
        assertEquals(PadKey.Letter('z'), pad.focused)
        repeat(7) { pad.move(PadAction.Right) }
        assertEquals(PadKey.Done, pad.focused)
        pad.move(PadAction.Right)
        assertEquals(PadKey.Delete, pad.focused)
        pad.focus(1, 9)
        repeat(2) { pad.move(PadAction.Down) }
        assertEquals(PadKey.Done, pad.focused)
        pad.move(PadAction.Down)
        assertFalse(pad.move(PadAction.Right))
        repeat(3) { pad.move(PadAction.Up) }
        assertEquals(PadKey.Letter('p'), pad.focused)
    }
}
