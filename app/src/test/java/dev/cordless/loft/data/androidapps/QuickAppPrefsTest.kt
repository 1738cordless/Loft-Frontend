package dev.cordless.loft.data.androidapps

import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.LaunchOutcome
import dev.cordless.loft.core.settings.LoftJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickAppPrefsTest {
    private fun app(activity: String) = InstalledApp(AppRef("example", activity, "Shared title"), null)
    private val a = app("First")
    private val b = app("Second")
    private val c = app("Third")
    private val installed = listOf(a, b, c)

    @Test fun newSlotsAreEmptyAndPinningMovesOneComponentWithoutClosingGaps() {
        val empty = QuickAppPrefs()
        assertEquals(listOf(null, null, null, null), empty.resolve(installed).pins)
        val prefs = empty.pin(0, a.key).pin(2, b.key).pin(3, a.key)
        val codec = QuickAppPrefs.serializer()
        val saved = LoftJson.decodeFromString(codec, LoftJson.encodeToString(codec, prefs))
        assertEquals(listOf(null, null, b, a), saved.resolve(installed).pins)
        assertEquals(listOf(null, null, null, a), saved.pin(2, null).resolve(installed).pins)
        assertTrue(saved.resolve(installed).recent.isEmpty())
        assertEquals(installed, saved.resolve(installed).all)
    }

    @Test fun onlySuccessfulLaunchesCountAndRecentSkipsPinsWithoutForgettingTheirOrder() {
        val prefs = QuickAppPrefs().record(a.ref, LaunchOutcome.Started).record(b.ref, LaunchOutcome.Started)
            .record(a.ref, LaunchOutcome.Started).record(c.ref, LaunchOutcome.Missing)
            .record(b.ref, LaunchOutcome.Refused).pin(1, a.key)
        assertEquals(listOf(b), prefs.resolve(installed).recent)
        assertEquals(listOf(a, b), prefs.pin(1, null).resolve(installed).recent)
    }

    @Test fun removedAppsLeaveEmptySlotsAndNeverLaunchFromSavedLabels() {
        val prefs = QuickAppPrefs().pin(1, a.key).pin(3, b.key).record(a.ref, LaunchOutcome.Started)
        val renamed = b.copy(ref = b.ref.copy(label = "New title"))
        val tray = prefs.resolve(listOf(c, renamed))
        assertEquals(listOf(null, null, null, renamed), tray.pins)
        assertTrue(tray.recent.isEmpty())
        assertEquals(listOf(c, renamed), tray.all)
    }
}