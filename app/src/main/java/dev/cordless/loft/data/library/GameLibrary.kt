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
    /** The folder [index] came from, or the first of them. */
    val folder: LibraryFolder? = null,
    /** A newly picked folder. It takes over when its scan is done, and until then nothing is lost. */
    val pending: LibraryFolder? = null,
    /** The last good index. Null means never scanned, which is not the same as an index without games. */
    val index: GameIndex? = null,
    /** Not null while scanning. */
    val scan: ScanProgress? = null,
    /** How the last scan, or the last attempt to start one, ended. */
    val last: ScanEnd? = null,
    /** The folders after the first one. */
    val more: List<LibraryFolder> = emptyList(),
    /** True when [pending] joins the others instead of taking over. */
    val adds: Boolean = false,
    val rules: List<FolderRule> = emptyList(),
    /** What is wrong with one of several folders, by its address. The others work, and its games are kept. */
    val troubles: Map<String, LibraryProblem> = emptyMap(),
) {
    val all: List<LibraryFolder> = listOfNotNull(folder) + more
}

/**
 * The player's games, from the folders they picked. All functions return at once, from any thread, and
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
        class Choose(val treeUri: String, val flags: Int, val adds: Boolean) : Command
        class Remove(val treeUri: String) : Command
        class Name(val folder: OtherFolder, val systemId: String?) : Command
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
    fun choose(treeUri: String, returnedFlags: Int) { commands.trySend(Command.Choose(treeUri, returnedFlags, adds = false)) }

    /** Like [choose], but the folders from before stay. Picking one of them again renews the access to it. */
    fun add(treeUri: String, returnedFlags: Int) { commands.trySend(Command.Choose(treeUri, returnedFlags, adds = true)) }

    /** Gives up one of several folders, its games and the access to it. The last one can only be replaced. */
    fun remove(treeUri: String) { commands.trySend(Command.Remove(treeUri)) }

    /** Picks the platform for one of [GameIndex.others], or takes that back with null, and looks into the folder it is in. */
    fun name(folder: OtherFolder, systemId: String?) { commands.trySend(Command.Name(folder, systemId)) }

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
                if (select(command.treeUri, command.flags, command.adds)) start(command.treeUri)
            }
            is Command.Remove -> drop(command.treeUri)
            is Command.Name -> rule(command.folder, command.systemId)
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
        val all = index?.sources ?: saved.all
        val pending = saved.pending?.takeIf { it.treeUri !in all.uris }
        val right = foldersOf(all, pending, saved.adds, saved.rules)
        if (index != null && saved != right) {
            saveFolders(right)
            saved.all.filter { it.treeUri !in all.uris }.forEach { grants.release(it.treeUri) }
        }
        val lost = all.filterNot { grants.isHeld(it.treeUri) }
        if (problem == null && lost.isNotEmpty() && lost.size == all.size) problem = LibraryProblem.AccessLost
        problem?.let { log("saved library: $it") }
        current.value = GameLibraryState(
            isLoaded = true, right.current, pending, index, last = problem?.let(ScanEnd::Failed), more = right.more, adds = right.adds, rules = right.rules,
            troubles = if (all.size > 1) lost.associate { it.treeUri to LibraryProblem.AccessLost } else emptyMap(),
        )
    }

    private val List<LibraryFolder>.uris get() = map { it.treeUri }

    private fun foldersOf(all: List<LibraryFolder>, pending: LibraryFolder?, adds: Boolean, rules: List<FolderRule>) =
        LibraryFolders(all.firstOrNull(), pending, all.drop(1), adds && pending != null, rules.filter { it.treeUri in all.uris })

    private fun GameLibraryState.folders() = foldersOf(all, pending, adds, rules)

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
    private fun select(treeUri: String, flags: Int, adds: Boolean): Boolean {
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
        val isKnown = treeUri in before.all.uris
        val pending = LibraryFolder(treeUri, "").takeIf { !isKnown }
        // Someone with several folders never loses them all by picking one.
        val joins = pending != null && before.folder != null && (adds || before.more.isNotEmpty())
        if (!saveFolders(foldersOf(before.all, pending, joins, before.rules))) {
            if (!isKnown && treeUri != before.pending?.treeUri) grants.release(treeUri)
            fail(LibraryProblem.SaveFailed)
            return false
        }
        before.pending?.treeUri?.takeIf { it != treeUri }?.let(grants::release)
        current.update { it.copy(pending = pending, adds = joins) }
        return true
    }

    private fun dropPending() {
        val pending = current.value.pending ?: return
        if (!saveFolders(current.value.copy(pending = null).folders())) return fail(LibraryProblem.SaveFailed)
        grants.release(pending.treeUri)
        current.update { it.copy(pending = null, adds = false, last = null) }
    }

    private suspend fun drop(treeUri: String) {
        if (current.value.all.size < 2 || treeUri !in current.value.all.uris) return
        stop()
        val before = current.value
        val left = before.all.filter { it.treeUri != treeUri }
        val folders = foldersOf(left, before.pending, before.adds, before.rules)
        val order = try { gameOrder(systems()) } catch (_: IOException) { return fail(LibraryProblem.NoSystems) }
        // Told once more, because someone may still be busy with the index before this one.
        val index = before.index?.let { old -> joined(left.map { old.partOf(it.treeUri) ?: emptyPart(it) }, order).copy(moves = old.moves) }
        if (index != null) {
            try { store.saveIndex(index) } catch (_: IOException) { return fail(LibraryProblem.SaveFailed) }
        }
        if (saveFolders(folders)) grants.release(treeUri)
        current.update { it.copy(folder = folders.current, more = folders.more, rules = folders.rules, index = index, last = null, troubles = it.troubles - treeUri) }
        log("a folder was removed")
        // A file that was in two of the folders was only listed for one of them.
        if (current.value.pending == null) start()
    }

    private suspend fun rule(folder: OtherFolder, systemId: String?) {
        val treeUri = folder.treeUri ?: current.value.folder?.treeUri ?: return
        val wasBusy = current.value.scan != null
        stop()
        val others = current.value.rules.filterNot { it.treeUri == treeUri && it.documentId == folder.documentId }
        val rules = if (systemId == null) others else others + FolderRule(treeUri, folder.documentId, folder.name, systemId)
        if (!saveFolders(current.value.copy(rules = rules).folders())) return fail(LibraryProblem.SaveFailed)
        current.update { it.copy(rules = rules) }
        // A new folder goes on where it was, and the rule waits for the next scan of the others.
        start(treeUri.takeIf { !wasBusy })
    }

    /** Scans the pending folder if there is one, then [only] that one, and otherwise all of them. */
    private fun start(only: String? = null) {
        val targets = current.value.let { now -> now.pending?.let { listOf(it.treeUri) } ?: only?.let(::listOf) ?: now.all.uris }
        if (targets.isEmpty()) return fail(LibraryProblem.NoFolder)
        current.update { it.copy(scan = ScanProgress(), last = null) }
        scanning = scope.launch { scan(targets) }
    }

    private suspend fun stop() {
        val job = scanning ?: return
        scanning = null
        job.cancelAndJoin()
        // Cancelled before its first step, a scan never got to say so itself.
        current.update { if (it.scan == null) it else it.copy(scan = null, last = ScanEnd.Cancelled) }
    }

    private suspend fun scan(targets: List<String>) {
        try {
            val before = current.value
            val catalog = if (targets.any(grants::isHeld)) systems() else throw StorageException(StorageProblem.AccessLost)
            if (catalog.isEmpty()) return fail(LibraryProblem.NoSystems)
            val fresh = mutableMapOf<String, GameIndex>()
            val troubles = mutableMapOf<String, LibraryProblem>()
            var first: StorageException? = null
            var done = ScanProgress(parts = targets.size)
            targets.forEachIndexed { number, treeUri ->
                val rules = before.rules.filter { it.treeUri == treeUri }.associate { it.documentId to it.systemId }
                try {
                    if (!grants.isHeld(treeUri)) throw StorageException(StorageProblem.AccessLost)
                    fresh[treeUri] = LibraryScanner(catalog, picked = rules).scan(openTree(treeUri), treeUri, before.index, now()) { progress ->
                        current.update { it.copy(scan = progress.after(done)) }
                    }
                } catch (e: StorageException) {
                    if (first == null) first = e
                    troubles[treeUri] = e.problem.told()
                }
                current.value.scan?.let { done = it.copy(part = number + 1, systemsBefore = it.systemsBefore + it.systemsTotal) }
            }
            if (fresh.isEmpty()) {
                if (before.more.isNotEmpty() && before.pending == null) current.update { it.copy(troubles = it.troubles + troubles) }
                throw first ?: StorageException(StorageProblem.Unavailable)
            }
            currentCoroutineContext().ensureActive()
            val all = if (before.pending == null) before.all else if (before.adds) before.all + before.pending else listOf(before.pending)
            val parts = all.map { folder ->
                fresh[folder.treeUri] ?: (before.index?.partOf(folder.treeUri) ?: emptyPart(folder)).let { if (folder.treeUri in troubles) it.unseen() else it }
            }
            // From here on it is one step. A cancel that comes now is too late.
            withContext(NonCancellable) { keep(joined(parts, gameOrder(catalog)), before.troubles - fresh.keys + troubles) }
        } catch (e: CancellationException) {
            current.update { it.copy(scan = null, last = ScanEnd.Cancelled) }
            log("scan cancelled")
            throw e
        } catch (e: StorageException) {
            fail(e.problem.told())
        } catch (_: IOException) {
            // The folder only ever fails with a StorageException, so this is the list of systems.
            fail(LibraryProblem.NoSystems)
        }
    }

    private fun StorageProblem.told() = when (this) {
        StorageProblem.AccessLost -> LibraryProblem.AccessLost
        StorageProblem.Missing -> LibraryProblem.FolderMissing
        StorageProblem.Unavailable -> LibraryProblem.FolderUnavailable
        StorageProblem.TooLarge -> LibraryProblem.TooLarge
    }

    /** Goes on counting where the folders before left off. */
    private fun ScanProgress.after(done: ScanProgress) = copy(
        folders = done.folders + folders, files = done.files + files, games = done.games + games,
        part = done.part, parts = done.parts, systemsBefore = done.systemsBefore,
    )

    private fun keep(scanned: GameIndex, troubles: Map<String, LibraryProblem>) {
        // Saved together with the index, so what hangs on an id can follow even after a restart.
        val index = scanned.copy(moves = movedGames(current.value.index, scanned))
        try {
            store.saveIndex(index)
        } catch (_: IOException) {
            return fail(LibraryProblem.SaveFailed)
        }
        val old = current.value.all
        val folders = foldersOf(index.sources, null, adds = false, current.value.rules)
        // Should this fail, the next start puts it right from the index.
        if (saveFolders(folders)) old.filter { it.treeUri !in folders.all.uris }.forEach { grants.release(it.treeUri) }
        current.update {
            it.copy(
                folder = folders.current, more = folders.more, rules = folders.rules, pending = null, adds = false, index = index,
                scan = null, last = ScanEnd.Finished, troubles = if (folders.more.isEmpty()) emptyMap() else troubles,
            )
        }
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
