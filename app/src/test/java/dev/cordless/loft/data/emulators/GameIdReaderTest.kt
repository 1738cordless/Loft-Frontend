package dev.cordless.loft.data.emulators

import java.io.IOException
import java.io.InputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameIdReaderTest {
    private fun read(name: String, content: ByteArray) = readGameId(name) { content.inputStream() }
    private fun read(name: String, text: String) = read(name, text.encodeToByteArray())

    @Test
    fun `the texts of an SFO are read, whatever else is in it`() {
        val texts = sfoTexts(sfo("APP_VER" to "01.00", "TITLE" to "Gäme", "TITLE_ID" to "PCSF00007"))
        assertEquals(mapOf("APP_VER" to "01.00", "TITLE" to "Gäme", "TITLE_ID" to "PCSF00007"), texts)
        val number = sfo("TITLE_ID" to "PCSF00007").also { it[22] = 0x04; it[23] = 0x04 }
        assertEquals("a number is not a text", emptyMap<String, String>(), sfoTexts(number))
    }

    @Test
    fun `a broken SFO says less and never fails`() {
        val good = sfo("TITLE" to "Game", "TITLE_ID" to "PCSF00007")
        assertNull(sfoTexts(ByteArray(0)))
        assertNull(sfoTexts("not one at all, just text".encodeToByteArray()))
        for (size in good.indices) sfoTexts(good.copyOf(size))
        val dice = Random(7)
        repeat(3_000) {
            val bad = good.copyOf()
            repeat(4) { bad[4 + dice.nextInt(bad.size - 4)] = dice.nextInt().toByte() }
            val id = read("PARAM.SFO", bad)
            assertTrue("$id", id == null || Regex("[A-Z0-9]{9}").matches(id))
        }
    }

    @Test
    fun `a store shortcut holds one number`() {
        listOf("steam", "epic", "gog", "amazon", "pcgame").forEach { assertEquals(it, "620", read("Game.$it", "620")) }
        listOf("\uFEFF620\r\n", "  620  \nmore", "[steamappid] 620", "[title_id]620").forEach { assertEquals(it, "620", read("Game.STEAM", it)) }
        listOf("", "0", "-5", "620 --exec", "620;rm", "../620", "six", "\n620", "1".repeat(21), "9".repeat(5000)).forEach {
            assertNull(it, read("Game [PCSF00007].steam", it))
        }
    }

    @Test
    fun `a title shortcut holds a title ID, or has it in its name`() {
        assertEquals("PCSF00007", read("Game.psvita", "PCSF00007\n"))
        assertEquals("PCSF00007", read("Game.psvita", "[title_id] pcsf00007"))
        assertEquals("NPUB30133", read("Game.ps3", "NPUB30133"))
        assertEquals("PCSE00001", read("Game [PCSE00001].psvita", ""))
        assertEquals("BLES01234", read("Game (BLES01234).ps3", ""))
        assertNull(read("Game.ps3", "PCSF0007"))
        assertNull(read("Game.psvita", "PCSF00007,-x"))
        assertNull(read("XPCSF000071.psvita", ""))
    }

    @Test
    fun `a ScummVM file holds a target as it was written, and never an option`() {
        listOf("made-up-1", "scumm:made_up", "MadeUp").forEach { assertEquals(it, read("Game.scummvm", "$it\r\n")) }
        listOf("", "-x", "--path=/sdcard", "a b", "a:-b", "a:b:c", "../a", "a/b", "a;b", "a#b", "a".repeat(200)).forEach {
            assertNull(it, read("made-up.scummvm", it))
        }
    }

    @Test
    fun `an archive is read up to the file that says it`() {
        val id = sfo("TITLE_ID" to "PCSB00042")
        assertEquals("PCSB00042", read("a.vpk", zipOf("eboot.bin" to ByteArray(100_000), "sce_sys/param.sfo" to id)))
        assertEquals("PCSB00042", read("a.zip", zipOf("app/PCSB00042/sce_sys/PARAM.SFO" to id)))
        assertNull("another file of that name", read("a.zip", zipOf("notsce_sys/param.sfo" to id)))
        assertEquals("the name is what is left", "PCSA00009", read("Game PCSA00009.vpk", zipOf("a" to ByteArray(3))))
        assertNull(read("a.vpk", "not a zip"))
        val whole = zipOf("eboot.bin" to Random(1).nextBytes(20_000), "sce_sys/param.sfo" to id)
        assertEquals("cut off, but it has a name", "PCSA00009", read("PCSA00009.zip", whole.copyOf(9_000)))
    }

    @Test
    fun `a package says it in its header`() {
        val header = byteArrayOf(0x7F) + "PKG".encodeToByteArray() + ByteArray(0x2C) + "EP9000-PCSF00007_00-WIPEOUT000000000".encodeToByteArray() + ByteArray(500)
        assertEquals("PCSF00007", read("a.pkg", header))
        assertNull(read("a.pkg", header.copyOf(0x40)))
        assertNull(read("a.pkg", header.copyOf().also { it[0] = 0 }))
    }

    @Test
    fun `a file that can't be read says nothing`() {
        assertNull(readGameId("a.steam") { null })
        assertNull(readGameId("a.steam") { throw IOException("content://secret") })
        val slow = object : InputStream() {
            private val rest = ArrayDeque("620".encodeToByteArray().toList())
            override fun read() = rest.removeFirstOrNull()?.toInt() ?: -1
            override fun read(into: ByteArray, offset: Int, length: Int): Int = read().also { if (it >= 0) into[offset] = it.toByte() }.let { if (it < 0) -1 else 1 }
        }
        assertEquals("in small pieces", "620", readGameId("a.steam") { slow })
        assertNull(read("Game.iso", "PCSF00007"))
    }
}
