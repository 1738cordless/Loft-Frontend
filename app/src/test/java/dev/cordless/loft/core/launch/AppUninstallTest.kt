package dev.cordless.loft.core.launch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppUninstallTest {
    private val own = "dev.test.launcher"
    private val ref = AppRef("dev.test.player", "dev.test.player.Main", "Player")
    private val installed = listOf(InstalledApp(ref, null))

    @Test
    fun `a renamed launcher entry targets its package and not its activity or label`() {
        assertEquals(ref.packageName, uninstallPackage(ref.copy(label = "Old title"), installed, own))
    }

    @Test
    fun `a missing or stale pin cannot fall back to a different launcher entry`() {
        assertNull(uninstallPackage(ref, null, own))
        assertNull(uninstallPackage(ref, emptyList(), own))
        assertNull(uninstallPackage(ref.copy(activity = "dev.test.player.Old"), installed, own))
        assertNull(uninstallPackage(ref.copy(packageName = "dev.test.other"), installed, own))
    }

    @Test
    fun `Loft itself is never a target`() {
        assertNull(uninstallPackage(ref, installed, ref.packageName))
    }
}