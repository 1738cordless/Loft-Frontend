package dev.cordless.loft.data.scrape

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class IiDbAccountTest {
    @get:Rule val temp = TemporaryFolder()
    private val sealer = object : Sealer {
        override fun seal(content: ByteArray) = content.reversedArray()
        override fun open(sealed: ByteArray) = sealed.reversedArray()
    }

    @Test fun `adding and removing iiDB never changes an existing SteamGridDB account`() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        val legacy = temp.root.resolve("art/accounts")
        assertEquals(KeyResult.Saved, PlayerKeys(legacy, sealer, io).saveSteamGridDb("steam-fixture"))
        val original = legacy.readBytes()
        assertEquals("loft-art-accounts", ArtPrincipal.SteamGridDb.alias)
        assertNotEquals(ArtPrincipal.SteamGridDb.alias, ArtPrincipal.IiDb.alias)
        fun steam() = ArtPrincipal.SteamGridDb.open(temp.root, io, sealer)
        fun iiDb() = ArtPrincipal.IiDb.open(temp.root, io, sealer)
        val grid = ArtAccount(this, ::steam) { error("Opening a saved key must be silent") }
        val second = ArtAccount(this, ::iiDb) { keys ->
            assertNull(keys.steamGridDbKey())
            assertEquals("iidb-fixture", keys.iiDbKey()?.reveal())
            null
        }
        runCurrent()
        assertTrue(grid.canScrape)
        assertFalse(second.canScrape)
        assertNull(grid.artAccess.iiDbKey())
        second.save(" iidb-fixture ")
        runCurrent()
        assertEquals(KeyState(KeyStatus.Verified, true), second.state.value)
        assertTrue(second.canScrape)
        assertNull(second.artAccess.steamGridDbKey())
        assertEquals("iidb-fixture", second.artAccess.iiDbKey()?.reveal())
        assertEquals("iidb-fixture", iiDb().iiDbKey()?.reveal())
        second.beforeKeyChange = {
            assertNull(second.artAccess.iiDbKey())
            assertEquals("steam-fixture", grid.artAccess.steamGridDbKey()?.reveal())
        }
        second.remove()
        runCurrent()
        assertEquals(KeyState(KeyStatus.Removed), second.state.value)
        assertNull(iiDb().iiDbKey())
        assertTrue(original.contentEquals(legacy.readBytes()))
        assertEquals("steam-fixture", steam().steamGridDbKey()?.reveal())
    }

    @Test fun `iiDB works alone and a refused key cannot be used for art`() = runTest {
        val keys = ArtPrincipal.IiDb.open(temp.root, StandardTestDispatcher(testScheduler), sealer)
        var problem: ScrapeProblem? = ScrapeProblem.AccountRefused
        val account = ArtAccount(this, { keys }) { problem }
        runCurrent()
        account.save("iidb-fixture")
        runCurrent()
        assertFalse(account.canScrape)
        assertNull(account.artAccess.iiDbKey())
        problem = null
        account.check()
        runCurrent()
        assertTrue(account.canScrape)
        assertNull(account.artAccess.steamGridDbKey())
        assertEquals("iidb-fixture", account.artAccess.iiDbKey()?.reveal())
    }
}