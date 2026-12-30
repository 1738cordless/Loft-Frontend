package dev.cordless.loft.ui.screens.setup

import kotlinx.coroutines.flow.StateFlow

/** Host owns the picker, persisted read grant, scan job and onboarding preference. */
interface SetupPort {
    val state: StateFlow<SetupState>
    fun chooseStorage(id: String)
    fun chooseFolder()
    fun rescan()
    fun cancelScan()
    fun finish()
}

/** Only app-specific artwork directories. Never a ROM path or a credential store. */
data class StorageOption(val id: String = "internal", val removable: Boolean = false, val label: String = "")

enum class SetupPhase { Storage, Folder, Scanning, Complete, Failed, Cancelled }

/** Publish immutable snapshots. Counts use display names in catalog order. Issues are short,
 * localized explanations, not exceptions, paths or URIs. Include unknown folders there too. */
data class SetupState(
    val phase: SetupPhase = SetupPhase.Storage,
    val storage: List<StorageOption> = listOf(StorageOption()),
    val selectedId: String = "internal",
    val files: Int = 0,
    val games: Int = 0,
    val systems: Map<String, Int> = emptyMap(),
    val issues: List<String> = emptyList(),
    val issueCount: Int = issues.size,
    val canRescan: Boolean = false,
) {
    internal val found = systems.filterValues { it > 0 }
    internal val total = found.values.sum()

    internal fun steps(): List<Step> = when (phase) {
        SetupPhase.Storage -> List(storage.size) { Step.Storage } + Step.Skip
        SetupPhase.Folder -> listOf(Step.Folder, Step.ChangeStorage, Step.Skip)
        SetupPhase.Scanning -> listOf(Step.Cancel)
        else -> buildList {
            val ready = phase == SetupPhase.Complete && total > 0
            if (ready) {
                add(Step.Continue)
                add(Step.Systems)
                if (issues.isNotEmpty()) add(Step.Issues)
            }
            if (canRescan) add(Step.Retry)
            add(Step.Folder)
            if (!ready && issues.isNotEmpty()) add(Step.Issues)
            if (!ready) add(Step.Skip)
        }
    }
}

internal enum class Step { Storage, ChangeStorage, Folder, Skip, Cancel, Retry, Continue, Systems, Issues }
