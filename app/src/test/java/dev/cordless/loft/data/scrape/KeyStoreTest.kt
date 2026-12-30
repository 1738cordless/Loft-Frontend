package dev.cordless.loft.data.scrape

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class KeyStoreTest {
    @get:Rule val temp = TemporaryFolder()
    private val file get() = temp.root.resolve("art/accounts")

    /** Not a real cipher, only enough to see that nothing is written as it is. */
    private class FlippingSealer(private val with: Int = 0x5A, var isBroken: Boolean = false) : Sealer {
        override fun seal(content: ByteArray) = if (isBroken) null else byteArrayOf(with.toByte()) + content.map { (it.toInt() xor with).toByte() }
        override fun open(sealed: ByteArray): ByteArray? =
            if (isBroken || sealed.firstOrNull() != with.toByte()) null else sealed.drop(1).map { (it.toInt() xor with).toByte() }.toByteArray()
    }

    private fun keys(sealer: Sealer = FlippingSealer()) = PlayerKeys(file, sealer, Dispatchers.IO)

    @Test fun `a key is there after a restart and never readable in the file`() = runBlocking {
        assertEquals(KeyResult.Saved, keys().saveSteamGridDb("  abc123DEF456 \n"))
        assertFalse("abc123" in file.readText(Charsets.ISO_8859_1))
        assertEquals("abc123DEF456", keys().steamGridDbKey()?.reveal())
        assertNull(keys().screenScraper())
    }

    @Test fun `without a key there is none`() = runBlocking { assertNull(keys().steamGridDbKey()) }

    @Test fun `what cannot be a key is refused and the old one stays`() = runBlocking {
        val keys = keys()
        keys.saveSteamGridDb("good-key")
        listOf("", "   ", "two words", "line\nbreak", "schlüssel", "x".repeat(257), "a\u0000b").forEach {
            assertEquals(it, KeyResult.NotAKey, keys.saveSteamGridDb(it))
        }
        assertEquals("good-key", keys.steamGridDbKey()?.reveal())
    }

    @Test fun `removing it removes the file`() = runBlocking {
        val keys = keys()
        keys.saveSteamGridDb("good-key")
        assertTrue(file.exists())
        keys.removeSteamGridDb()
        assertFalse(file.exists())
        assertNull(keys.steamGridDbKey())
    }

    @Test fun `a failed read is not cached as a missing key`() = runBlocking {
        val sealer = FlippingSealer()
        assertEquals(KeyResult.Saved, keys(sealer).saveSteamGridDb("fixture"))
        val reopened = keys(sealer)
        sealer.isBroken = true
        assertNull(reopened.steamGridDbKey())
        sealer.isBroken = false
        assertTrue(reopened.steamGridDbKey() != null)
    }

    @Test fun `a file from another device or a damaged one never supplies a key`() = runBlocking {
        keys(FlippingSealer(1)).saveSteamGridDb("good-key")
        assertNull(keys(FlippingSealer(2)).steamGridDbKey())
        file.writeBytes(ByteArray(0))
        assertNull(keys().steamGridDbKey())
    }

    @Test fun `when it cannot be encrypted it is not saved at all`() = runBlocking {
        val keys = keys(FlippingSealer(isBroken = true))
        assertEquals(KeyResult.NotSaved, keys.saveSteamGridDb("good-key"))
        assertFalse(file.exists())
        assertNull(keys.steamGridDbKey())
    }
}