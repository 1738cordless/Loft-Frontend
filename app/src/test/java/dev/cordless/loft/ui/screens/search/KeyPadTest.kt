package dev.cordless.loft.ui.screens.search

import dev.cordless.loft.core.input.PadAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyPadTest {
    private fun KeyPad.write(words: String) = words.forEach { type(if (it == ' ') PadKey.Space(1) else PadKey.Letter(it)) }

    @Test
    fun `every row is ten columns wide`() {
        listOf(true, false).forEach { done -> keyRows(done).forEach { row -> assertEquals(10, row.sumOf { it.span }) } }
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
    fun `passing over the wide space key keeps the column`() {
        val pad = KeyPad()
        pad.focus(2, 8)
        pad.move(PadAction.Down)
        assertEquals(PadKey.Space(3), pad.focused)
        pad.move(PadAction.Up)
        assertEquals(PadKey.Letter('l'), pad.focused)
    }
}
