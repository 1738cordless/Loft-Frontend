package dev.cordless.loft.data.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistsTest {
    private fun cue(text: String) = cueFiles(text.toByteArray())

    @Test fun `cue sheets name files with and without quotes`() {
        assertEquals(listOf("a b.bin"), cue("CATALOG 1\nfile \"a b.bin\" binary\n TRACK 01 AUDIO"))
        assertEquals(listOf("a b.bin"), cue("FILE a b.bin BINARY"))
        assertEquals(listOf("a.wav"), cue("\tFILE a.wav WAVE\r\n"))
        assertEquals(listOf("a.bin"), cue("FILE \"a.bin\" BINARY\nFILE \"a.bin\" BINARY"))
        assertEquals(emptyList<String>(), cue("REM FILE \"a.bin\" BINARY\nTITLE \"FILE\""))
    }

    @Test fun `playlists skip notes and blank lines`() {
        assertEquals(listOf("a.chd", "b #2.chd"), m3uEntries("#EXTM3U\n\n  a.chd  \nb #2.chd\n".toByteArray()))
    }

    @Test fun `old encodings are read, and files that are not text are refused`() {
        assertEquals(listOf("caf\u00e9.chd"), m3uEntries("caf\u00e9.chd".toByteArray(Charsets.ISO_8859_1)))
        assertEquals(listOf("\u65e5.chd"), m3uEntries("\uFEFF\u65e5.chd".toByteArray(Charsets.UTF_16LE)))
        assertNull(m3uEntries(byteArrayOf(1, 0, 2, 0, 3)))
        assertNull(cueFiles(byteArrayOf(0)))
    }
}
