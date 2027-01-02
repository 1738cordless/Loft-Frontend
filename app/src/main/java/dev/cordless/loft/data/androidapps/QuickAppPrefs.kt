package dev.cordless.loft.data.androidapps

import androidx.datastore.core.DataStore
import dev.cordless.loft.AppContainer
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.LaunchOutcome
import dev.cordless.loft.core.settings.JsonStore
import dev.cordless.loft.core.settings.jsonDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.Serializable

internal const val QUICK_SLOTS = 4
private const val HISTORY_LIMIT = 16

/** Save only launcher components. Labels, icons and launch targets always come from the live list. */
@Serializable
internal data class QuickAppPrefs(
    private val slots: List<String?> = emptyList(),
    private val history: List<String> = emptyList(),
) {
    fun pin(slot: Int, key: String?): QuickAppPrefs {
        if (slot !in 0 until QUICK_SLOTS) return this
        return copy(slots = List(QUICK_SLOTS) { i ->
            if (i == slot) key else slots.getOrNull(i)?.takeUnless { it == key }
        })
    }

    fun record(ref: AppRef, outcome: LaunchOutcome): QuickAppPrefs {
        if (outcome != LaunchOutcome.Started) return this
        val key = "${ref.packageName}/${ref.activity}"
        return copy(history = (listOf(key) + history).distinct().take(HISTORY_LIMIT))
    }

    fun resolve(all: List<InstalledApp>): QuickApps {
        val installed = all.associateBy { it.key }
        val seen = mutableSetOf<String>()
        val pins = List(QUICK_SLOTS) { slots.getOrNull(it)?.takeIf(seen::add)?.let(installed::get) }
        val recent = history.take(HISTORY_LIMIT).filter(seen::add).mapNotNull(installed::get)
        return QuickApps(pins, recent, all)
    }
}

internal data class QuickApps(
    val pins: List<InstalledApp?>,
    val recent: List<InstalledApp>,
    val all: List<InstalledApp>,
)

/** One process-wide writer, independent of the Android dock's categories and library reindexing. */
internal class QuickAppStore(store: DataStore<QuickAppPrefs>, scope: CoroutineScope) {
    constructor(app: AppContainer) : this(
        jsonDataStore(app.context.filesDir.resolve("quick-apps.json"), QuickAppPrefs.serializer(), QuickAppPrefs(), app.io),
        app.io,
    )

    private val prefs = JsonStore(store, QuickAppPrefs(), scope, bestEffort = true)
    suspend fun awaitLoaded() = prefs.awaitLoaded()
    fun resolve(all: List<InstalledApp>) = prefs.value.resolve(all)
    fun pin(slot: Int, key: String?) = prefs.update { it.pin(slot, key) }

    fun record(ref: AppRef, outcome: LaunchOutcome) {
        if (outcome == LaunchOutcome.Started) prefs.update { it.record(ref, outcome) }
    }
}