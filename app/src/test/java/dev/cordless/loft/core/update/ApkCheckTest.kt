package dev.cordless.loft.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ApkCheckTest {
    @get:Rule val folder = TemporaryFolder()

    private val installed = ApkIdentity("dev.cordless.loft.dev", 10001, 30, setOf("aa"))
    private val update = installed.copy(versionCode = 10002)

    private fun check(update: ApkIdentity?) = checkIdentity(update, installed, androidLevel = 33)

    @Test fun `a newer Loft with the same key passes`() = assertNull(check(update))

    @Test fun `each way Android would refuse has its own reason`() {
        assertEquals(UpdateProblem.Unreadable, check(null))
        assertEquals(UpdateProblem.WrongApp, check(update.copy(packageName = "dev.cordless.loft")))
        assertEquals(UpdateProblem.NotNewer, check(update.copy(versionCode = 10001)))
        assertEquals(UpdateProblem.NotNewer, check(update.copy(versionCode = 9000)))
        assertEquals(UpdateProblem.NeedsNewerAndroid, check(update.copy(minSdk = 34)))
        assertEquals(UpdateProblem.DifferentKey, check(update.copy(signers = setOf("bb"))))
    }

    @Test fun `signers must match exactly`() {
        assertEquals(UpdateProblem.DifferentKey, check(update.copy(signers = emptySet())))
        assertEquals(UpdateProblem.DifferentKey, check(update.copy(signers = setOf("aa", "bb"))))
        assertEquals(
            UpdateProblem.DifferentKey,
            checkIdentity(update.copy(signers = emptySet()), installed.copy(signers = emptySet()), 33),
        )
    }

    @Test fun `version numbers beyond 32 bits compare correctly`() {
        assertNull(check(update.copy(versionCode = 1L shl 33)))
    }

    @Test fun `the file must be the published one byte for byte`() {
        val file = folder.newFile().apply { writeBytes(ApkBytes) }
        assertNull(checkFile(file, buildOf()))
        assertEquals(UpdateProblem.WrongHash, checkFile(file, buildOf().copy(sha256 = "0".repeat(64))))
        file.writeBytes(ApkBytes.copyOf(100))
        assertEquals(UpdateProblem.WrongSize, checkFile(file, buildOf()))
    }

    @Test fun `hashes read like everyone else's`() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256("abc".toByteArray()))
    }
}
