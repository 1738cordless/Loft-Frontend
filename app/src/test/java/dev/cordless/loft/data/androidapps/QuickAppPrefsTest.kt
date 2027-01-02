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
        assertEquals(List(6) { null }, empty.resolve(installed).pins)
        val prefs = empty.pin(0, a.key).pin(2, b.key).pin(3, a.key)
        val codec = QuickAppPrefs.serializer()
        val saved = LoftJson.decodeFromString(codec, LoftJson.encodeToString(codec, prefs))
        assertEquals(listOf(null, null, b, a, null, null), saved.resolve(installed).pins)
        assertEquals(listOf(null, null, null, a, null, null), saved.pin(2, null).resolve(installed).pins)
        assertTrue(saved.resolve(installed).recent.isEmpty())
        assertEquals(installed, saved.resolve(installed).all)
    }

    @Test fun fourSlotSaveKeepsItsGapsAndAddsTwoUsableSlotsWithoutLosingHistory() {
        val codec = QuickAppPrefs.serializer()
        val legacy = """{"slots":[null,"${a.key}",null,"${b.key}"],"history":["${c.key}"]}"""
        val prefs = LoftJson.decodeFromString(codec, legacy)
        assertEquals(listOf(null, a, null, b, null, null), prefs.resolve(installed).pins)
        assertEquals(listOf(c), prefs.resolve(installed).recent)
        val extra = app("Fourth")
        val updated = prefs.pin(4, c.key).pin(5, extra.key)
        val saved = LoftJson.decodeFromString(codec, LoftJson.encodeToString(codec, updated))
        assertEquals(listOf(null, a, null, b, c, extra), saved.resolve(installed + extra).pins)
        assertEquals(updated, saved.pin(6, a.key))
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
        assertEquals(listOf(null, null, null, renamed, null, null), tray.pins)
        assertTrue(tray.recent.isEmpty())
        assertEquals(listOf(c, renamed), tray.all)
    }
}