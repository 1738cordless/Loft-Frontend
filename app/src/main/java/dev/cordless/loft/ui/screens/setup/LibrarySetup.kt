package dev.cordless.loft.ui.screens.setup

import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.data.library.GameLibrary
import dev.cordless.loft.data.library.GameLibraryState
import dev.cordless.loft.data.library.IssueKind
import dev.cordless.loft.data.library.LibraryProblem
import dev.cordless.loft.data.library.ScanEnd
import dev.cordless.loft.data.library.ScanProgress
import dev.cordless.loft.dual.LoftActivity
import dev.cordless.loft.ui.shell.Place
import java.io.File
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal const val DEVICE_STORAGE = "internal"

/** Only the app's private directory on each mounted card; never a user-supplied path. */
internal fun mediaHomes(context: Context): Map<StorageOption, File> = buildMap {
    put(StorageOption(), context.noBackupFilesDir.resolve("library-art"))
    val manager = context.getSystemService(StorageManager::class.java) ?: return@buildMap
    try {
        for (dir in context.getExternalFilesDirs(null).filterNotNull()) {
            if (!Environment.isExternalStorageRemovable(dir) || Environment.getExternalStorageState(dir) != Environment.MEDIA_MOUNTED) continue
            val card = manager.getStorageVolume(dir) ?: continue
            val id = card.uuid ?: continue
            put(StorageOption(id, true), dir.resolve("library-art"))
        }
    } catch (_: SecurityException) {
        // Removal while enumerating cards must not redirect the player's choice to another disk.
    }
}

/** The room on the disk that [home] is on. The folder itself may not exist yet. */
private fun StorageOption.measured(home: File): StorageOption {
    val disk = generateSequence(home) { it.parentFile }.firstOrNull { it.exists() } ?: return this
    return copy(free = disk.usableSpace, total = disk.totalSpace)
}

internal fun phaseFor(state: GameLibraryState): SetupPhase = when {
    state.scan != null -> SetupPhase.Scanning
    state.last is ScanEnd.Failed -> SetupPhase.Failed
    state.last is ScanEnd.Cancelled -> SetupPhase.Cancelled
    state.index != null -> SetupPhase.Complete
    else -> SetupPhase.Folder
}

/** The step a start of Loft opens on. One that was cut short goes on where it was. */
internal fun firstStep(isSetUp: Boolean, state: GameLibraryState): SetupPhase? = when {
    isSetUp -> null
    state.pending != null && state.last == null -> SetupPhase.Cancelled
    state.pending != null || state.folder != null -> null
    else -> SetupPhase.Welcome
}

/** Where the platform being read ends on a bar from 0 to 1. */
internal fun ScanProgress.reach(): Float? = share?.let { if (systemsTotal == 0) it else (part + ((systemsDone + 1f) / systemsTotal).coerceAtMost(1f)) / parts }

internal class LibrarySetup(
    private val app: AppContainer,
    private val folders: GameLibrary,
    private val catalog: Deferred<List<SystemDef>>,
) : SetupPort {
    private val current = MutableStateFlow(SetupState(phase = SetupPhase.Welcome))
    override val state = current.asStateFlow()

    /** A step the player is on that has nothing to do with the folder. Null follows the library. */
    private val opened = MutableStateFlow<SetupPhase?>(SetupPhase.Welcome)
    private val context = app.context
    private var pickerMissing = false

    init {
        refreshStorage()
        app.io.launch {
            app.settings.awaitLoaded()
            val defs = catalog.await()
            val places = defs.withIndex().associate { (place, def) -> def.id to place }
            fun found(id: String, games: Int) = places[id]?.let { place ->
                val def = defs[place]
                FoundSystem(def.id, def.name, def.shortName, def.mark, place, games)
            }
            current.update { it.copy(folderNames = defs.mapNotNull { def ->
                def.folders.firstOrNull()?.let { folder -> found(def.id, 0)?.copy(shortName = folder) }
            }) }
            var previous: GameIndex? = null
            var systems = emptyList<FoundSystem>()
            var issues = emptyList<SetupIssue>()
            var tracker = FoundTracker()
            var isFirst = true
            combine(folders.state.filter { it.isLoaded }, opened, app.settings.state, ::Triple).collect { (_, _, settings) ->
                // Read again, so a step that was just left can never come back for a moment.
                val library = folders.state.value
                val open = opened.value
                if (isFirst) {
                    isFirst = false
                    val step = firstStep(settings.setupDone, library)
                    if (step != open) {
                        opened.value = step
                        return@collect
                    }
                }
                val index = library.index
                if (previous !== index) {
                    previous = index
                    systems = index?.counts.orEmpty().mapNotNull { (id, games) -> found(id, games) }
                    issues = index?.let(::describeIssues).orEmpty()
                }
                val scan = library.scan
                if (scan == null) tracker = FoundTracker()
                val arrived = scan?.let { tracker.onProgress(it.systemId, it.games) }.orEmpty()
                val problem = (library.last as? ScanEnd.Failed)?.problem
                current.update { it.copy(
                    phase = open?.takeIf { scan == null } ?: phaseFor(library),
                    scan = scan?.let { now -> ScanView(
                        now.share, now.reach(), now.games, now.systemId?.let { id -> places[id]?.let { place -> defs[place].name } },
                        arrived.mapNotNull { id -> found(id, 0) }, now.systemsBefore + now.systemsTotal,
                    ) },
                    systems = systems,
                    issues = issues,
                    issueCount = index?.issueCount ?: 0,
                    problem = problem?.let { context.getString(it.message()) },
                    retryFirst = problem?.mayPass == true,
                    canRescan = library.pending != null || library.folder != null,
                    isFirstRun = !settings.setupDone,
                    scannedAt = index?.scannedAt,
                ) }
            }
        }
    }

    fun refreshStorage() {
        app.io.launch {
            app.settings.awaitLoaded()
            val storage = mediaHomes(context).map { (place, home) -> place.measured(home) }
            current.update { it.copy(storage = storage, selectedId = app.settings.state.value.mediaVolume) }
        }
    }

    fun open(storage: Boolean) {
        refreshStorage()
        opened.value = SetupPhase.Storage.takeIf { storage && folders.state.value.scan == null }
        current.update { it.copy(phase = opened.value ?: phaseFor(folders.state.value)) }
        app.session.go(Place.Setup)
    }

    override fun chooseStorage(id: String) {
        if (current.value.storage.none { it.id == id }) return
        app.settings.update { it.copy(mediaVolume = id) }
        current.update { it.copy(selectedId = id, phase = phaseFor(folders.state.value)) }
        opened.value = null
    }

    override fun chooseFolder() {
        opened.value = null
        if ((app.host as? LoftActivity)?.chooseRomFolder() != true) {
            pickerMissing = true
            current.update { it.copy(phase = SetupPhase.Failed, problem = context.getString(R.string.library_picker_missing)) }
        } else if (pickerMissing) {
            pickerMissing = false
            current.update { it.copy(phase = SetupPhase.Folder, problem = null) }
        }
    }

    override fun rescan() { opened.value = null; folders.refresh() }
    override fun cancelScan() = folders.cancel()

    /** Leaves for where the setup was opened from, which is Home the first time. */
    override fun finish() {
        if (folders.state.value.scan != null) return
        if (folders.state.value.pending != null && folders.state.value.folder != null) folders.keepCurrentFolder()
        app.settings.update { it.copy(setupDone = true) }
        app.session.go(app.session.dockPlace)
    }

    private fun describeIssues(index: GameIndex) = index.issues.map { SetupIssue(it.name, context.getString(it.kind.help())) }
}

/** Trouble that may be over by itself, so the same folder is worth another try before a new one. */
internal val LibraryProblem.mayPass get() = when (this) {
    LibraryProblem.FolderMissing, LibraryProblem.FolderUnavailable, LibraryProblem.SaveFailed,
    LibraryProblem.NoSystems, LibraryProblem.SavedIndexUnreadable -> true
    else -> false
}

internal fun IssueKind.help() = when (this) {
    IssueKind.FolderUnreadable -> R.string.setup_issue_unreadable
    IssueKind.FolderRepeated -> R.string.setup_issue_repeated
    IssueKind.FolderTooDeep -> R.string.setup_issue_deep
    IssueKind.PlaylistUnreadable -> R.string.setup_issue_playlist
    IssueKind.PlaylistEmpty -> R.string.setup_issue_playlist_empty
    IssueKind.PlaylistNested -> R.string.setup_issue_playlist_nested
    IssueKind.PartMissing -> R.string.setup_issue_part
    IssueKind.PartOutsideFolder -> R.string.setup_issue_part_outside
}

internal fun LibraryProblem.message() = when (this) {
    LibraryProblem.AccessLost, LibraryProblem.NoReadAccess, LibraryProblem.AccessNotKept -> R.string.library_access
    LibraryProblem.NoFolder, LibraryProblem.NotAFolder, LibraryProblem.FolderMissing, LibraryProblem.FolderUnavailable -> R.string.library_check_folder
    LibraryProblem.NoSystems -> R.string.library_catalog_missing
    LibraryProblem.SaveFailed -> R.string.library_disk_full
    LibraryProblem.SavedIndexUnreadable -> R.string.library_scan_again
    LibraryProblem.TooLarge -> R.string.library_too_large
}
