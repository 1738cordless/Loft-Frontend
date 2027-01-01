package dev.cordless.loft.data.scrape

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnlargeTest {
    private fun grey(level: Int) = (0xFF shl 24) or (level * 0x010101)

    @Test fun `one colour stays that colour and the same size stays the same picture`() {
        assertTrue(enlarged(IntArray(12) { 0xFF336699.toInt() }, 4, 3, 9, 7).all { it == 0xFF336699.toInt() })
        val picture = IntArray(20) { grey(it * 12) }
        assertArrayEquals(picture, enlarged(picture, 5, 4, 5, 4))
    }

    @Test fun `an edge comes out steeper than a straight stretch would make it`() {
        val edge = IntArray(8) { grey(if (it < 4) 40 else 200) }
        val wide = enlarged(edge, 8, 1, 16, 1).map { it and 0xFF }
        // Stretched evenly, the two in the middle would be 80 and 160.
        assertTrue("${wide[7]} and ${wide[8]}", wide[7] < 80 && wide[8] > 160)
        assertEquals(40, wide.first())
        assertEquals(200, wide.last())
    }

    @Test fun `the same picture is told from another one`() {
        val one = IntArray(256) { grey(it) }
        assertEquals(0f, apart(one, one), 0f)
        assertTrue(apart(one, IntArray(256) { grey((it + 3).coerceAtMost(255)) }) < 9f)
        assertTrue(apart(one, one.reversedArray()) > 50f)
        assertEquals(255f, apart(one, IntArray(4)), 0f)
    }

    @Test fun `a photo and a plain PNG are solid, a PNG with transparency is not`() {
        val png = ByteArray(40).also { byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47).copyInto(it) }
        assertTrue(isSolidPicture(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0)))
        assertTrue(isSolidPicture(png.copyOf().also { it[25] = 2 }))
        assertEquals(false, isSolidPicture(png.copyOf().also { it[25] = 6 }))
        assertEquals(false, isSolidPicture(ByteArray(0)))
    }
}
