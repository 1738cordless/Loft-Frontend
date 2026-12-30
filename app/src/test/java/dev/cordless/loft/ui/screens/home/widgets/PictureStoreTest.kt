package dev.cordless.loft.ui.screens.home.widgets

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class PictureStoreTest {
    @Test
    fun `a picture up to the limit is copied whole`() {
        val bytes = ByteArray(20_000) { it.toByte() }
        val out = ByteArrayOutputStream()
        assertTrue(copyUpTo(20_000, ByteArrayInputStream(bytes), out))
        assertArrayEquals(bytes, out.toByteArray())
    }

    @Test
    fun `a bigger one is refused without reading all of it`() {
        val source = ByteArrayInputStream(ByteArray(1_000_000))
        assertFalse(copyUpTo(20_000, source, ByteArrayOutputStream()))
        assertTrue(source.available() > 900_000)
    }

    @Test
    fun `two pictures move at once and the focused one comes first`() {
        val moving = listOf("a", "b", "c")
        assertEquals(setOf("a", "b"), choosePlaying(moving, null, 2))
        assertEquals(setOf("c", "a"), choosePlaying(moving, "c", 2))
        assertEquals(setOf("a", "b"), choosePlaying(moving, "a still one", 2))
        assertEquals(setOf("b"), choosePlaying(moving, "b", 1))
    }
}
