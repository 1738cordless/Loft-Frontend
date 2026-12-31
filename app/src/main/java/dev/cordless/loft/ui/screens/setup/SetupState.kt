package dev.cordless.loft.ui.screens.setup

import dev.cordless.loft.data.catalog.SystemMark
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
data class StorageOption(
    val id: String = "internal",
    val removable: Boolean = false,
    /** In bytes; a total of 0 means the space is not known. */
    val free: Long = 0,
    val total: Long = 0,
) {
    /** How much is in use, from 0 to 1, or null when that is not known. */
    val used: Float? get() = if (total > 0) (1f - free.toFloat() / total).coerceIn(0f, 1f) else null
}

/** What a storage place is called: by what it is, never by the name written on the card. */
internal sealed interface StorageName {
    data object Internal : StorageName

    /** [number] is null for the only card or the first one. */
    data class Card(val number: Int?) : StorageName
}

internal fun storageNames(options: List<StorageOption>): List<StorageName> {
    var cards = 0
    return options.map { if (it.removable) StorageName.Card((++cards).takeIf { place -> place > 1 }) else StorageName.Internal }
}

enum class SetupPhase { Welcome, Storage, Folder, Scanning, Complete, Failed, Cancelled }

/** A platform with games. [hue] is a place in the list of system colours. */
data class FoundSystem(
    val id: String, val name: String, val shortName: String, val mark: SystemMark = SystemMark.Controller,
    val hue: Int = 0, val games: Int = 0,
)

/** One thing the player can put right: what it is about, and what to do. */
data class SetupIssue(val name: String, val help: String)

/** A scan that is under way. [reach] is where the platform being read now ends, see [SetupState]. */
data class ScanView(
    val share: Float? = null,
    val reach: Float? = null,
    val games: Int = 0,
    val reading: String? = null,
    val arrived: List<FoundSystem> = emptyList(),
    val slots: Int = 0,
)

/** Publish immutable snapshots. Counts are in catalog order. Issues are short, localized
 * explanations, not exceptions, paths or URIs. */
data class SetupState(
    val phase: SetupPhase = SetupPhase.Storage,
    val storage: List<StorageOption> = listOf(StorageOption()),
    val selectedId: String = "internal",
    val scan: ScanView? = null,
    val systems: List<FoundSystem> = emptyList(),
    val issues: List<SetupIssue> = emptyList(),
    val issueCount: Int = issues.size,
    /** Why the last scan failed, in one plain sentence. */
    val problem: String? = null,
    val canRescan: Boolean = false,
    /** The same folder may well work the next time, as when a card was out. */
    val retryFirst: Boolean = false,
    /** False when an old player comes back to change something. */
    val isFirstRun: Boolean = true,
    val scannedAt: Long? = null,
    /** Some of the folder names Loft knows. */
    val folderNames: List<FoundSystem> = emptyList(),
) {
    internal val found = systems.filter { it.games > 0 }
    internal val total = found.sumOf { it.games }

    /** The boxes on the hands, row by row. The first one is the most useful thing to do next. */
    internal fun rows(): List<List<Step>> = when (phase) {
        SetupPhase.Welcome -> listOf(listOf(Step.Start), listOf(Step.Skip))
        SetupPhase.Storage -> listOf(List(storage.size) { Step.Storage }, listOf(Step.Skip))
        SetupPhase.Folder -> listOf(listOf(Step.Folder), listOf(Step.ChangeStorage, Step.Skip))
        SetupPhase.Scanning -> listOf(listOf(Step.Cancel))
        SetupPhase.Complete, SetupPhase.Failed, SetupPhase.Cancelled -> {
            val isReady = phase == SetupPhase.Complete && total > 0
            val again = Step.Retry.takeIf { canRescan }
            val main = when {
                isReady -> Step.Continue
                again != null && (phase == SetupPhase.Cancelled || retryFirst) -> again
                else -> Step.Folder
            }
            val others = listOfNotNull(again, Step.Folder, if (isReady) Step.Issues.takeIf { issues.isNotEmpty() } else Step.Skip)
            listOf(listOf(main), others - main)
        }
    }

    internal fun steps(): List<Step> = rows().flatten()

    /** Everything but the running scan, which changes many times a second and is drawn on its own. */
    internal fun still() = copy(scan = null)
}

/** Where B leads. Null leaves the setup. */
internal fun SetupState.before(): SetupPhase? = when {
    !isFirstRun -> null
    phase == SetupPhase.Welcome || phase == SetupPhase.Storage -> SetupPhase.Welcome
    phase == SetupPhase.Folder -> SetupPhase.Storage
    else -> SetupPhase.Folder
}

internal enum class Step { Start, Storage, ChangeStorage, Folder, Skip, Cancel, Retry, Continue, Issues }
