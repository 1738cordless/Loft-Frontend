package dev.cordless.loft.data.androidapps

import androidx.datastore.core.DataStore
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.LaunchOutcome
import java.io.IOException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class QuickAppStoreTest {
    private val a = InstalledApp(AppRef("example", "First", "First"), null)
    private val b = InstalledApp(AppRef("example", "Second", "Second"), null)
    private val installed = listOf(a, b)

    private class Storage(var saved: QuickAppPrefs) : DataStore<QuickAppPrefs> {
        var failRead = false
        var failWrite = false
        var writes = 0

        override val data = flow {
            if (failRead) throw IOException("Read failed")
            emit(saved)
        }

        override suspend fun updateData(transform: suspend (QuickAppPrefs) -> QuickAppPrefs): QuickAppPrefs {
            writes++
            if (failWrite) throw IOException("Write failed")
            saved = transform(saved)
            return saved
        }
    }

    @Test fun failedReadUnblocksTrayAndKeepsEarlyAndLaterChangesOffDisk() = runTest {
        val original = QuickAppPrefs().pin(3, a.key)
        val disk = Storage(original).apply { failRead = true }
        val store = QuickAppStore(disk, this)
        store.record(a.ref, LaunchOutcome.Started)
        withTimeout(1_000) { store.awaitLoaded() }

        disk.failRead = false
        store.pin(1, b.key)
        runCurrent()
        val tray = store.resolve(installed)
        assertEquals(listOf(a), tray.recent)
        assertEquals(b, tray.pins[1])
        assertEquals(0, disk.writes)
        assertEquals(original, disk.saved)
    }

    @Test fun failedWriteKeepsHistoryAndNextEditSavesTheLatestState() = runTest {
        val original = QuickAppPrefs().pin(3, b.key)
        val disk = Storage(original).apply { failWrite = true }
        val store = QuickAppStore(disk, this)
        store.awaitLoaded()
        store.record(a.ref, LaunchOutcome.Started)
        runCurrent()
        assertEquals(1, disk.writes)
        assertEquals(original, disk.saved)
        assertEquals(listOf(a), store.resolve(installed).recent)
        assertEquals(b, store.resolve(installed).pins[3])

        disk.failWrite = false
        store.pin(1, b.key)
        runCurrent()
        assertEquals(original.record(a.ref, LaunchOutcome.Started).pin(1, b.key), disk.saved)
    }
}