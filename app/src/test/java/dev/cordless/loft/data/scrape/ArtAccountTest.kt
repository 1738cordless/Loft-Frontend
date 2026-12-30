package dev.cordless.loft.data.scrape

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArtAccountTest {
    @get:Rule val temp = TemporaryFolder()
    private val sealer = object : Sealer {
        override fun seal(content: ByteArray) = content.reversedArray()
        override fun open(sealed: ByteArray) = sealed.reversedArray()
    }

    @Test fun `art requests lose access before replacement and removal drain active downloads`() = runTest {
        val keys = PlayerKeys(temp.root.resolve("accounts"), sealer, kotlinx.coroutines.test.StandardTestDispatcher(testScheduler))
        val account = ArtAccount(this, { keys }) { null }
        runCurrent()
        assertFalse(account.canScrape)
        account.save("fixture")
        runCurrent()
        assertEquals(true, account.canScrape)
        val drained = mutableListOf<KeyStatus>()
        account.beforeKeyChange = {
            assertFalse(account.canScrape)
            assertEquals(null, account.artAccess.steamGridDbKey())
            drained += account.state.value.status
        }
        account.save("changed")
        runCurrent()
        assertEquals(true, account.canScrape)
        account.remove()
        runCurrent()
        assertEquals(listOf(KeyStatus.Saving, KeyStatus.Removing), drained)
        assertFalse(account.canScrape)
        assertEquals(null, account.artAccess.steamGridDbKey())
        assertEquals(null, account.artAccess.screenScraper())
    }

    @Test fun `load is silent, save checks once, retry and remove do not leave a live request`() = runTest {
        val keys = PlayerKeys(temp.root.resolve("accounts"), sealer, kotlinx.coroutines.test.StandardTestDispatcher(testScheduler))
        var calls = 0
        var cancelled = false
        val account = ArtAccount(this, { keys }) {
            calls++
            if (calls == 1) ScrapeProblem.AccountRefused else try { awaitCancellation() } finally { cancelled = true }
        }
        runCurrent()
        assertEquals(KeyStatus.Empty, account.state.value.status)
        account.save("bad input")
        runCurrent()
        assertEquals(KeyStatus.Invalid, account.state.value.status)
        assertEquals(0, calls)
        account.save("fixture")
        runCurrent()
        assertEquals(KeyStatus.Refused, account.state.value.status)
        assertEquals(1, calls)
        account.check()
        account.check()
        runCurrent()
        assertEquals(2, calls)
        account.remove()
        runCurrent()
        assertTrue(cancelled)
        assertFalse(account.state.value.saved)
        account.check()
        runCurrent()
        assertEquals(2, calls)
    }

    @Test fun `an unreadable account stays removable and a later check retries decryption`() = runTest {
        val file = temp.newFile()
        val dispatcher = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)
        val stored = PlayerKeys(file, sealer, dispatcher)
        assertEquals(KeyResult.Saved, stored.saveSteamGridDb("fixture"))
        var locked = true
        val temporaryFailure = object : Sealer by sealer {
            override fun open(sealed: ByteArray) = if (locked) null else sealer.open(sealed)
        }
        val keys = PlayerKeys(file, temporaryFailure, dispatcher)
        var checks = 0
        val account = ArtAccount(this, { keys }) { checks++; null }
        runCurrent()
        assertEquals(KeyState(KeyStatus.StorageUnavailable, true), account.state.value)
        account.check()
        runCurrent()
        assertEquals(0, checks)
        locked = false
        account.check()
        runCurrent()
        assertEquals(KeyState(KeyStatus.Verified, true), account.state.value)
        assertEquals(1, checks)
    }

    @Test fun `a damaged file can be removed without a readable key`() = runTest {
        val file = temp.newFile()
        val keys = PlayerKeys(file, sealer, kotlinx.coroutines.test.StandardTestDispatcher(testScheduler))
        val account = ArtAccount(this, { keys }) { error("No network check expected") }
        runCurrent()
        assertEquals(KeyState(KeyStatus.StorageUnavailable, true), account.state.value)
        account.remove()
        runCurrent()
        assertEquals(KeyState(KeyStatus.Removed), account.state.value)
        assertFalse(file.exists())
    }

    @Test fun `saving offline persists but never claims a successful check or retries on restart`() = runTest {
        val file = temp.newFile()
        val dispatcher = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)
        fun store() = PlayerKeys(file, sealer, dispatcher)
        val first = ArtAccount(this, ::store) { ScrapeProblem.Offline }
        runCurrent()
        first.save("fixture")
        runCurrent()
        assertEquals(KeyState(KeyStatus.Offline, true), first.state.value)
        var checked = false
        val second = ArtAccount(this, ::store) { checked = true; null }
        runCurrent()
        assertEquals(KeyState(KeyStatus.Saved, true), second.state.value)
        assertFalse(checked)
        second.check()
        runCurrent()
        assertEquals(KeyState(KeyStatus.Verified, true), second.state.value)
    }
}
