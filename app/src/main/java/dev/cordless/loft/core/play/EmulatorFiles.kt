package dev.cordless.loft.core.play

import android.content.Context
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.core.settings.JsonStore
import dev.cordless.loft.data.emulators.EmulatorChoices
import dev.cordless.loft.data.emulators.LaunchLog
import dev.cordless.loft.data.emulators.LoadedEmulators
import dev.cordless.loft.data.emulators.SavedDocument
import dev.cordless.loft.data.emulators.loadEmulators
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.File
import java.io.IOException

private const val BUNDLED = "catalog/emulators.json"
private const val OWN = "overrides.json"
private const val OWN_AT_MOST = 1024 * 1024L

internal fun readBundled(context: Context): String = context.assets.open(BUNDLED).use { it.readBytes().decodeToString() }

/** Reads the bundled or fetched emulators and the player's own file. Call it again after one of them has changed. */
suspend fun readEmulators(context: Context): LoadedEmulators = runInterruptible(Dispatchers.IO) {
    val loaded = loadEmulators(readBundled(context), readOwn(context.filesDir.resolve(OWN)), readOwn(context.filesDir.resolve(FETCHED)))
    DebugLog.add("Emulators", "${loaded.set.emulators.size} known, ${loaded.problems.size} problems in the files")
    loaded
}

/** Null when there is no file. One that can't be read counts as an empty one, which is then refused with a reason. */
internal fun readOwn(file: File): String? = when {
    !file.isFile -> null
    file.length() > OWN_AT_MOST -> ""
    else -> try {
        file.readText()
    } catch (_: IOException) {
        ""
    }
}

class JsonDocument<T>(private val store: JsonStore<T>) : SavedDocument<T> {
    override val state get() = store.state
    override suspend fun awaitLoaded() = store.awaitLoaded()
    override fun update(change: (T) -> T) = store.update(change)
}

fun savedChoices(context: Context, io: CoroutineScope): SavedDocument<EmulatorChoices> = JsonDocument(
    JsonStore(context.filesDir.resolve("emulator-choices.json"), EmulatorChoices.serializer(), EmulatorChoices(), io),
)

// Not backed up: it is about this device only.
fun savedLaunchLog(context: Context, io: CoroutineScope): SavedDocument<LaunchLog> = JsonDocument(
    JsonStore(context.noBackupFilesDir.resolve("launch-log.json"), LaunchLog.serializer(), LaunchLog(), io),
)
