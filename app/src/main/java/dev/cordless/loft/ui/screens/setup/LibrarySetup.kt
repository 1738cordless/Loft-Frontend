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
import dev.cordless.loft.dual.LoftActivity
import dev.cordless.loft.ui.shell.Place
import java.io.File
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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
            put(StorageOption(id, true, card.getDescription(context)), dir.resolve("library-art"))
        }
    } catch (_: SecurityException) {
        // Removal while enumerating cards must not redirect the player's choice to another disk.
    }
}

internal fun phaseFor(state: GameLibraryState): SetupPhase = when {
    state.scan != null -> SetupPhase.Scanning
    state.last is ScanEnd.Failed -> SetupPhase.Failed
    state.last is ScanEnd.Cancelled -> SetupPhase.Cancelled
    state.index != null -> SetupPhase.Complete
    else -> SetupPhase.Folder
}

internal class LibrarySetup(
    private val app: AppContainer,
    private val folders: GameLibrary,
    private val catalog: Deferred<List<SystemDef>>,
) : SetupPort {
    private val current = MutableStateFlow(SetupState())
    override val state = current.asStateFlow()
    private val storageFirst = MutableStateFlow(true)
    private val context = app.context
    private var pickerMissing = false

    init {
        refreshStorage()
        app.io.launch {
            app.settings.awaitLoaded()
            val names = catalog.await().associate { it.id to it.name }
            var previous: GameIndex? = null
            var counts = emptyMap<String, Int>()
            var issues = emptyList<String>()
            combine(folders.state, storageFirst, ::Pair).collect { (library, start) ->
                val index = library.index
                if (previous !== index) {
                    previous = index
                    counts = index?.counts.orEmpty().mapKeys { names[it.key] ?: it.key }
                    issues = index?.let(::describeIssues).orEmpty()
                }
                val problem = (library.last as? ScanEnd.Failed)?.problem
                val problems = if (problem == null) issues else listOf(context.getString(problem.message()))
                current.update { it.copy(
                    phase = if (start) SetupPhase.Storage else phaseFor(library),
                    files = library.scan?.files ?: 0,
                    games = library.scan?.games ?: index?.games?.size ?: 0,
                    systems = counts,
                    issues = problems,
                    issueCount = if (problem == null) (index?.issueCount ?: 0) + (index?.unknownFolders?.size ?: 0) else 1,
                    canRescan = library.pending != null || library.folder != null,
                ) }
            }
        }
    }

    fun refreshStorage() {
        app.io.launch {
            app.settings.awaitLoaded()
            val storage = mediaHomes(context).keys.toList()
            current.update { it.copy(storage = storage, selectedId = app.settings.state.value.mediaVolume) }
        }
    }

    fun open(storage: Boolean) {
        refreshStorage()
        storageFirst.value = storage && folders.state.value.scan == null
        current.update { it.copy(phase = if (storageFirst.value) SetupPhase.Storage else phaseFor(folders.state.value)) }
        app.session.go(Place.Setup)
    }

    override fun chooseStorage(id: String) {
        if (current.value.storage.none { it.id == id }) return
        app.settings.update { it.copy(mediaVolume = id) }
        current.update { it.copy(selectedId = id, phase = phaseFor(folders.state.value)) }
        storageFirst.value = false
    }

    override fun chooseFolder() {
        storageFirst.value = false
        if ((app.host as? LoftActivity)?.chooseRomFolder() != true) {
            pickerMissing = true
            current.update { it.copy(phase = SetupPhase.Failed, issues = listOf(context.getString(R.string.library_picker_missing)), issueCount = 1) }
        } else if (pickerMissing) {
            pickerMissing = false
            current.update { it.copy(phase = SetupPhase.Folder, issues = emptyList(), issueCount = 0) }
        }
    }

    override fun rescan() { storageFirst.value = false; folders.refresh() }
    override fun cancelScan() = folders.cancel()
    override fun finish() {
        if (folders.state.value.scan != null) return
        if (folders.state.value.pending != null && folders.state.value.folder != null) folders.keepCurrentFolder()
        app.settings.update { it.copy(setupDone = true) }
        app.session.go(Place.Home)
    }

    private fun describeIssues(index: GameIndex) = buildList {
        for (entry in index.unknownFolders.take(100)) add(context.getString(R.string.library_unknown, entry.name))
        for (issue in index.issues) add(context.getString(when (issue.kind) {
            IssueKind.FolderRepeated -> R.string.library_repeated
            IssueKind.FolderTooDeep -> R.string.library_deep
            IssueKind.FolderUnreadable -> R.string.library_unreadable
            IssueKind.PartMissing, IssueKind.PartOutsideFolder -> R.string.library_missing_part
            else -> R.string.library_playlist
        }, issue.name))
    }
}

internal fun LibraryProblem.message() = when (this) {
    LibraryProblem.AccessLost, LibraryProblem.NoReadAccess, LibraryProblem.AccessNotKept -> R.string.library_access
    LibraryProblem.NoFolder, LibraryProblem.NotAFolder, LibraryProblem.FolderMissing, LibraryProblem.FolderUnavailable -> R.string.library_check_folder
    LibraryProblem.NoSystems -> R.string.library_catalog_missing
    LibraryProblem.SaveFailed -> R.string.library_disk_full
    LibraryProblem.SavedIndexUnreadable -> R.string.library_scan_again
    LibraryProblem.TooLarge -> R.string.library_too_large
}
