package dev.cordless.loft.data.library

import android.content.Context
import androidx.core.net.toUri
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.core.storage.FolderGrants
import dev.cordless.loft.core.storage.FolderTree
import dev.cordless.loft.core.storage.GrantResult
import dev.cordless.loft.core.storage.SafFolderGrants
import dev.cordless.loft.core.storage.SafFolderTree
import dev.cordless.loft.core.storage.StorageException
import dev.cordless.loft.core.storage.StorageProblem
import dev.cordless.loft.data.catalog.SystemDef
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LibraryProblem {
    /** Scan was asked for before a folder was picked. */
    NoFolder,
    NotAFolder,
    NoReadAccess,
    AccessNotKept,

    /** The player, or Android, took the permission back. Picking the folder again fixes it. */
    AccessLost,
    FolderMissing,
    FolderUnavailable,
    TooLarge,
    NoSystems,
    SaveFailed,

    /** The folder is still known, so a scan brings everything back. */
    SavedIndexUnreadable,
}

sealed interface ScanEnd {
    data object Finished : ScanEnd
    data object Cancelled : ScanEnd
    data class Failed(val problem: LibraryProblem) : ScanEnd
}

data class GameLibraryState(
    /** False until what was saved has been read. */
    val isLoaded: Boolean = false,
    /** The folder [index] came from. */
    val folder: LibraryFolder? = null,
    /** A newly picked folder. It takes over when its scan is done, and until then nothing is lost. */
    val pending: LibraryFolder? = null,
    /** The last good index. Null means never scanned, which is not the same as an index without games. */
    val index: GameIndex? = null,
    /** Not null while scanning. */
    val scan: ScanProgress? = null,
    /** How the last scan, or the last attempt to start one, ended. */
    val last: ScanEnd? = null,
)

/**
 * The player's games, from one folder they picked. All functions return at once, from any thread, and
 * are carried out in order. What they did shows up in [state].
 */
class GameLibrary(
    private val grants: FolderGrants,
    private val openTree: (treeUri: String) -> FolderTree,
    private val store: LibraryStore,
    private val systems: suspend () -> List<SystemDef>,
    /** Must run in the background: folders and files are read on it. */
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = { DebugLog.add("Library", it) },
) {
    private sealed interface Command {
        class Choose(val treeUri: String, val flags: Int) : Command
        data object Refresh : Command
        data object Cancel : Command
        data object KeepCurrent : Command
    }

    private val commands = Channel<Command>(Channel.UNLIMITED)
    private val current = MutableStateFlow(GameLibraryState())
    val state: StateFlow<GameLibraryState> = current.asStateFlow()

    private var scanning: Job? = null

    init {
        scope.launch {
            load()
            if (isOutdated()) start()
            for (command in commands) carryOut(command)
        }
    }

    /** Takes lasting read access to a picked folder and scans it. [returnedFlags] are the flags of the picker's answer. */
    fun choose(treeUri: String, returnedFlags: Int) { commands.trySend(Command.Choose(treeUri, returnedFlags)) }

    /** Scans the pending folder if there is one, and otherwise the current one. Does nothing during a scan. */
    fun refresh() { commands.trySend(Command.Refresh) }

    /** Stops a scan. The last good index stays. */
    fun cancel() { commands.trySend(Command.Cancel) }

    /** Gives up the pending folder and the access to it. */
    fun keepCurrentFolder() { commands.trySend(Command.KeepCurrent) }

    private suspend fun carryOut(command: Command) {
        when (command) {
            is Command.Choose -> {
                stop()
                if (select(command.treeUri, command.flags)) start()
            }
            Command.Refresh -> if (scanning?.isActive != true) start()
            Command.Cancel -> stop()
            Command.KeepCurrent -> if (current.value.pending != null) {
                stop()
                dropPending()
            }
        }
    }

    private fun load() {
        var problem: LibraryProblem? = null
        val index = try {
            store.loadIndex()
        } catch (_: IOException) {
            problem = LibraryProblem.SavedIndexUnreadable
            null
        }
        val saved = try {
            store.loadFolders()
        } catch (_: IOException) {
            if (index == null) problem = LibraryProblem.SavedIndexUnreadable
            null
        } ?: LibraryFolders()
        // The index is saved before the folders. If Loft was closed in between, the index is right.
        val folder = index?.let { LibraryFolder(it.treeUri, it.folderName) } ?: saved.current
        val pending = saved.pending?.takeIf { it.treeUri != folder?.treeUri }
        if (index != null && saved != LibraryFolders(folder, pending)) {
            saveFolders(LibraryFolders(folder, pending))
            saved.current?.treeUri?.takeIf { it != folder?.treeUri }?.let(grants::release)
        }
        if (problem == null && folder != null && !grants.isHeld(folder.treeUri)) problem = LibraryProblem.AccessLost
        problem?.let { log("saved library: $it") }
        current.value = GameLibraryState(isLoaded = true, folder, pending, index, last = problem?.let(ScanEnd::Failed))
    }

    /** True after an update that taught Loft new systems: the games are there, but no scan ever looked for them. */
    private suspend fun isOutdated(): Boolean {
        val now = current.value
        val index = now.index ?: return false
        if (now.last != null || now.pending != null) return false
        val known = try { systems() } catch (_: IOException) { return false }
        if (known.isEmpty() || index.lookedFor == GameIndex.lookingFor(known)) return false
        log("other systems than in the last scan, so it scans again")
        return true
    }

    /** True when there is something new to scan. */
    private fun select(treeUri: String, flags: Int): Boolean {
        val problem = when (grants.take(treeUri, flags)) {
            GrantResult.Kept -> null
            GrantResult.NotAFolder -> LibraryProblem.NotAFolder
            GrantResult.NoReadAccess -> LibraryProblem.NoReadAccess
            GrantResult.NotKept -> LibraryProblem.AccessNotKept
        }
        if (problem != null) {
            fail(problem)
            return false
        }
        val before = current.value
        val pending = LibraryFolder(treeUri, "").takeIf { treeUri != before.folder?.treeUri }
        if (!saveFolders(LibraryFolders(before.folder, pending))) {
            if (treeUri != before.folder?.treeUri && treeUri != before.pending?.treeUri) grants.release(treeUri)
            fail(LibraryProblem.SaveFailed)
            return false
        }
        before.pending?.treeUri?.takeIf { it != treeUri }?.let(grants::release)
        current.update { it.copy(pending = pending) }
        return true
    }

    private fun dropPending() {
        val pending = current.value.pending ?: return
        if (!saveFolders(LibraryFolders(current.value.folder, null))) return fail(LibraryProblem.SaveFailed)
        grants.release(pending.treeUri)
        current.update { it.copy(pending = null, last = null) }
    }

    private fun start() {
        val target = current.value.let { it.pending ?: it.folder } ?: return fail(LibraryProblem.NoFolder)
        current.update { it.copy(scan = ScanProgress(), last = null) }
        scanning = scope.launch { scan(target.treeUri) }
    }

    private suspend fun stop() {
        val job = scanning ?: return
        scanning = null
        job.cancelAndJoin()
        // Cancelled before its first step, a scan never got to say so itself.
        current.update { if (it.scan == null) it else it.copy(scan = null, last = ScanEnd.Cancelled) }
    }

    private suspend fun scan(treeUri: String) {
        try {
            if (!grants.isHeld(treeUri)) throw StorageException(StorageProblem.AccessLost)
            val catalog = systems()
            if (catalog.isEmpty()) return fail(LibraryProblem.NoSystems)
            val index = LibraryScanner(catalog).scan(openTree(treeUri), treeUri, current.value.index, now()) { progress ->
                current.update { it.copy(scan = progress) }
            }
            currentCoroutineContext().ensureActive()
            // From here on it is one step. A cancel that comes now is too late.
            withContext(NonCancellable) { keep(index) }
        } catch (e: CancellationException) {
            current.update { it.copy(scan = null, last = ScanEnd.Cancelled) }
            log("scan cancelled")
            throw e
        } catch (e: StorageException) {
            fail(
                when (e.problem) {
                    StorageProblem.AccessLost -> LibraryProblem.AccessLost
                    StorageProblem.Missing -> LibraryProblem.FolderMissing
                    StorageProblem.Unavailable -> LibraryProblem.FolderUnavailable
                    StorageProblem.TooLarge -> LibraryProblem.TooLarge
                },
            )
        } catch (_: IOException) {
            // The folder only ever fails with a StorageException, so this is the list of systems.
            fail(LibraryProblem.NoSystems)
        }
    }

    private fun keep(scanned: GameIndex) {
        // Saved together with the index, so what hangs on an id can follow even after a restart.
        val index = scanned.copy(moves = movedGames(current.value.index, scanned))
        try {
            store.saveIndex(index)
        } catch (_: IOException) {
            return fail(LibraryProblem.SaveFailed)
        }
        val old = current.value.folder
        val folder = LibraryFolder(index.treeUri, index.folderName)
        // Should this fail, the next start puts it right from the index.
        val isSaved = saveFolders(LibraryFolders(folder, null))
        if (isSaved) old?.treeUri?.takeIf { it != folder.treeUri }?.let(grants::release)
        current.update { it.copy(folder = folder, pending = null, index = index, scan = null, last = ScanEnd.Finished) }
        log("scan finished: ${index.counts.size} systems, ${index.games.size} games, ${index.issueCount} issues, ${index.moves.size} moved")
    }

    private fun saveFolders(folders: LibraryFolders): Boolean = try {
        store.saveFolders(folders)
        true
    } catch (_: IOException) {
        log("the chosen folder could not be saved")
        false
    }

    private fun fail(problem: LibraryProblem) {
        current.update { it.copy(scan = null, last = ScanEnd.Failed(problem)) }
        log("scan failed: $problem")
    }

    companion object {
        /**
         * The library on a real device. Its files are left out of backups, because access to a folder does
         * not move to another device, and file names are private.
         */
        fun on(context: Context, scope: CoroutineScope, systems: suspend () -> List<SystemDef>): GameLibrary {
            val resolver = context.applicationContext.contentResolver
            return GameLibrary(
                SafFolderGrants(resolver),
                openTree = { SafFolderTree(resolver, it.toUri()) },
                FileLibraryStore(context.noBackupFilesDir.resolve("library")),
                systems, scope,
            )
        }
    }
}
