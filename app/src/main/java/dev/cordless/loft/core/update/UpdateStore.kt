package dev.cordless.loft.core.update

import android.content.Context
import dev.cordless.loft.core.settings.JsonStore
import dev.cordless.loft.core.settings.LoftSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.Serializable

@Serializable
data class UpdateMemory(
    /** The newest version seen, so the dot survives a restart. */
    val known: UpdateBuild? = null,
    /** The version that ran last time. A higher one now means Loft was just updated. */
    val lastRunCode: Long = 0,
)

/** What the updater remembers between runs. */
interface UpdateStore {
    suspend fun awaitLoaded()
    val checksByItself: Boolean
    var lastCheck: Long
    var memory: UpdateMemory
}

class SavedUpdateStore(context: Context, private val settings: JsonStore<LoftSettings>, io: CoroutineScope) : UpdateStore {
    // Not backed up: on another device it would announce an update that never happened there.
    private val file = JsonStore(
        context.noBackupFilesDir.resolve("updates.json"), UpdateMemory.serializer(), UpdateMemory(), io,
    )

    override suspend fun awaitLoaded() {
        settings.awaitLoaded()
        file.awaitLoaded()
    }

    override val checksByItself get() = settings.state.value.checkForUpdates
    override var lastCheck: Long
        get() = settings.state.value.lastUpdateCheck
        set(value) = settings.update { it.copy(lastUpdateCheck = value) }
    override var memory: UpdateMemory
        get() = file.state.value
        set(value) = file.update { value }
}
