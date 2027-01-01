package dev.cordless.loft.data.scrape

import org.junit.Assert.assertEquals
import org.junit.Test

class SolidWebpTest {
    private fun webp(kind: String, at: Int, flags: Int) = ByteArray(32).also { bytes ->
        "RIFF".forEachIndexed { i, c -> bytes[i] = c.code.toByte() }
        "WEBP".forEachIndexed { i, c -> bytes[8 + i] = c.code.toByte() }
        kind.forEachIndexed { i, c -> bytes[12 + i] = c.code.toByte() }
        bytes[at] = flags.toByte()
    }

    @Test
    fun `the first bytes of a picture say whether anything shines through`() {
        assertEquals("plain", true, isSolidWebp(webp("VP8 ", 20, 0xFF)))
        assertEquals("lossless and solid", true, isSolidWebp(webp("VP8L", 24, 0x0F)))
        assertEquals("lossless and see-through", false, isSolidWebp(webp("VP8L", 24, 0x10)))
        assertEquals("with a profile and solid", true, isSolidWebp(webp("VP8X", 20, 0x20)))
        assertEquals("with transparency", false, isSolidWebp(webp("VP8X", 20, 0x10)))
        assertEquals("its pictures may not fill it", false, isSolidWebp(webp("VP8X", 20, 0x02)))
    }

    @Test
    fun `anything unclear counts as see-through`() {
        assertEquals(false, isSolidWebp(ByteArray(0)))
        assertEquals(false, isSolidWebp(webp("VP8L", 24, 0).copyOf(20)))
        assertEquals(false, isSolidWebp(webp("ALPH", 20, 0)))
        assertEquals(false, isSolidWebp("not a picture, but long enough to be one".toByteArray()))
    }
}
