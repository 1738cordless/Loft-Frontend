package dev.cordless.loft.data.library

import dev.cordless.loft.core.storage.FolderTree
import dev.cordless.loft.core.storage.StorageException
import dev.cordless.loft.core.storage.StorageProblem
import dev.cordless.loft.core.storage.TreeDocument
import dev.cordless.loft.data.catalog.NaturalOrder
import dev.cordless.loft.data.catalog.SystemDef
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** How far a scan has come. The totals are not known until it ends, so there is no percentage to show. */
data class ScanProgress(
    val folders: Int = 0,
    val files: Int = 0,
    val games: Int = 0,
    val systemId: String? = null,
    /** Systems that are read, and how many folders of systems were found. The total is 0 until that is known. */
    val systemsDone: Int = 0,
    val systemsTotal: Int = 0,
) {
    /** 0 to 1, or null while it is still finding out how much there is. */
    val share: Float? get() = if (systemsTotal > 0) systemsDone.toFloat() / systemsTotal else null
}

/** What keeps a strange folder from filling the memory or never ending. */
data class ScanLimits(
    val documents: Int = 200_000,
    /** Folders inside a system's folder. */
    val depth: Int = 12,
    /** How far under the chosen folder a system's folder may be. */
    val systemDepth: Int = 3,
    val playlistBytes: Int = 256 * 1024,
    val issues: Int = 200,
)

/** Reads a chosen folder once, from top to bottom, and never changes anything in it. */
class LibraryScanner(private val systems: List<SystemDef>, private val limits: ScanLimits = ScanLimits()) {
    /**
     * Throws [StorageException] when the chosen folder itself can't be read. Trouble further down is
     * listed as an issue, and the games in there are taken over from [previous].
     */
    suspend fun scan(
        tree: FolderTree,
        treeUri: String,
        previous: GameIndex?,
        at: Long,
        onProgress: (ScanProgress) -> Unit = {},
    ): GameIndex = Scan(tree, treeUri, previous?.takeIf { it.treeUri == treeUri }, at, onProgress).run()

    private inner class Scan(
        private val tree: FolderTree,
        private val treeUri: String,
        private val previous: GameIndex?,
        private val at: Long,
        private val onProgress: (ScanProgress) -> Unit,
    ) {
        private val byFolder = systems.flatMap { system -> system.folders.map { fold(it) to system } }.toMap()
        private val folders = mutableListOf<IndexedFolder>()
        private val visited = mutableSetOf<String>()
        private val unreadable = mutableSetOf<String>()
        private val emptyLists = mutableSetOf<String>()
        private val games = mutableListOf<LibraryGame>()
        private val unknown = mutableListOf<UnknownFolder>()
        private val issues = mutableListOf<ScanIssue>()
        private var issueCount = 0
        private var documents = 0
        private var progress = ScanProgress()

        suspend fun run(): GameIndex {
            val root = tree.root()
            explore(root, parent = null, depth = 0)
            // A card can be taken out halfway. Then everything after it only looked unreadable or empty.
            tree.root()
            val order = systems.withIndex().associate { (place, system) -> system.id to place }
            val listed = withKept(games.distinctBy { it.id })
                .sortedWith(compareBy<LibraryGame> { order[it.systemId] }.thenBy(NaturalOrder) { it.title }.thenBy { it.id })
            show { copy(games = listed.size, systemId = null) }
            return GameIndex(
                GameIndex.SCHEMA_VERSION, treeUri, root.name, at, isFullScan = unreadable.isEmpty(), folders = emptyList(),
                listed, unknown, issues, issueCount,
            ).withFoldersFrom(folders)
        }

        /** Looks for system folders. True when there is one here or below. */
        private suspend fun explore(folder: TreeDocument, parent: Int?, depth: Int): Boolean {
            val system = byFolder[fold(folder.name)]
            if (system != null) {
                readSystem(system, folder, parent)
                return true
            }
            if (!isNew(folder, null)) return true
            val place = add(folder, parent)
            val inside = mutableListOf<TreeDocument>()
            var files = 0
            val isRead = open(folder, null) { if (it.isFolder) inside += it else files++ }
            if (!isRead) return true
            var hasSystem = depth == 0
            inside.forEach { child ->
                if (depth < limits.systemDepth) {
                    if (explore(child, place, depth + 1)) hasSystem = true
                }
            }
            if (hasSystem) return true
            // Only the highest folder is worth telling, so it takes the place of the ones below it.
            val below = descendants(place)
            unknown.removeAll { it.documentId in below }
            unknown += UnknownFolder(folder.id, folder.name, files)
            return false
        }

        private fun descendants(place: Int): Set<String> {
            val places = mutableSetOf(place)
            // A folder is always added after the one above it.
            for (i in place + 1..folders.lastIndex) if (folders[i].parent in places) places += i
            return places.mapTo(mutableSetOf()) { folders[it].documentId }
        }

        private suspend fun readSystem(system: SystemDef, top: TreeDocument, parent: Int?) {
            if (!isNew(top, system)) return
            show { copy(systemId = system.id) }
            val usesLists = system.extensions.any { it == "cue" || it == "m3u" }
            val found = mutableListOf<ScannedFolder>()
            val waiting = ArrayDeque(listOf(Waiting(top, null, 0)))
            while (waiting.isNotEmpty()) {
                val next = waiting.removeLast()
                val folder = ScannedFolder(add(next.document, next.parent?.place ?: parent), next.document.name, next.parent)
                next.parent?.folders?.add(folder)
                val inside = mutableListOf<TreeDocument>()
                val isRead = open(next.document, system) { document ->
                    when {
                        document.isFolder -> inside += document
                        // Tracks have other endings than games, so they are only kept where a list may name them.
                        usesLists || endingOf(document.name) in system.extensions -> folder.files += document
                    }
                }
                if (!isRead) continue
                found += folder
                inside.forEach { child ->
                    when {
                        next.depth + 1 > limits.depth -> report(IssueKind.FolderTooDeep, child.name, system)
                        isNew(child, system) -> waiting += Waiting(child, folder, next.depth + 1)
                    }
                }
            }
            val grouper = GameGrouper(
                system, tree.authority,
                read = { document ->
                    currentCoroutineContext().ensureActive()
                    try {
                        tree.read(document.id, limits.playlistBytes)
                    } catch (e: StorageException) {
                        if (e.problem != StorageProblem.TooLarge) tree.root()
                        throw e
                    }
                },
                report = { kind, name -> report(kind, name, system) },
            )
            val grouped = grouper.group(found)
            games += grouped.games
            emptyLists += grouped.emptyLists
            show { copy(games = games + grouped.games.size) }
        }

        /** False when the folder can't be opened. Throws when that is because the chosen folder is gone. */
        private suspend fun open(folder: TreeDocument, system: SystemDef?, onEach: (TreeDocument) -> Unit): Boolean {
            currentCoroutineContext().ensureActive()
            var files = 0
            // Handed over only when the list is whole, because half a folder must not count as read.
            val listed = mutableListOf<TreeDocument>()
            try {
                tree.list(folder.id) { document ->
                    if (document.name.startsWith(".")) return@list
                    if (!document.isFolder) files++
                    if (++documents > limits.documents) throw StorageException(StorageProblem.TooLarge)
                    listed += document
                }
            } catch (e: StorageException) {
                if (e.problem == StorageProblem.TooLarge) throw e
                tree.root()
                unreadable += folder.id
                report(IssueKind.FolderUnreadable, folder.name, system)
                return false
            }
            listed.forEach(onEach)
            show { copy(folders = folders + 1, files = this.files + files) }
            return true
        }

        private fun isNew(folder: TreeDocument, system: SystemDef?): Boolean {
            if (visited.add(folder.id)) return true
            report(IssueKind.FolderRepeated, folder.name, system)
            return false
        }

        private fun add(folder: TreeDocument, parent: Int?): Int {
            folders += IndexedFolder(folder.id, folder.name, parent)
            return folders.lastIndex
        }

        private fun report(kind: IssueKind, name: String, system: SystemDef?) {
            issueCount++
            if (issues.size < limits.issues) issues += ScanIssue(kind, name, system?.id)
        }

        private fun show(change: ScanProgress.() -> ScanProgress) {
            progress = progress.change()
            onProgress(progress)
        }

        /** Adds the games of [previous] that this scan had no way to see. */
        private fun withKept(found: List<LibraryGame>): List<LibraryGame> {
            val before = previous ?: return found
            if (unreadable.isEmpty()) return found
            val isHidden = BooleanArray(before.folders.size)
            before.folders.forEachIndexed { place, folder ->
                isHidden[place] = folder.documentId in unreadable || folder.parent?.let { isHidden[it] } == true
            }
            val known = systems.mapTo(mutableSetOf()) { it.id }
            val now = found.associateByTo(LinkedHashMap()) { it.id }
            val places = PlaceKeeper(before.folders)
            before.games.forEach { game ->
                val isOutOfSight = isHidden[game.file.folder]
                if (game.systemId !in known || !isOutOfSight && game.parts.none { isHidden[it.folder] }) return@forEach
                // Its list is in a folder that did open. If the list is gone, then so is the game.
                val isStillThere = isOutOfSight || game.file.documentId in emptyLists || now[game.id]?.isComplete == false
                if (!isStillThere) return@forEach
                now[game.id] = game.copy(
                    file = places.move(game.file), parts = game.parts.map(places::move), isUnconfirmed = true,
                )
            }
            val inside = now.values.filter { it.isUnconfirmed }.flatMapTo(mutableSetOf()) { game -> game.parts.map { it.documentId } }
            return now.values.filterNot { it.file.documentId in inside }
        }

        /** Moves files of the old folder list to the new one, adding folders this scan never reached. */
        private inner class PlaceKeeper(private val old: List<IndexedFolder>) {
            private val places = folders.withIndex().associateTo(mutableMapOf()) { (place, folder) -> folder.documentId to place }

            fun move(file: GameFile) = file.copy(folder = placeOf(file.folder))

            private fun placeOf(oldPlace: Int): Int {
                val folder = old[oldPlace]
                places[folder.documentId]?.let { return it }
                val parent = folder.parent?.let(::placeOf)
                folders += folder.copy(parent = parent)
                return folders.lastIndex.also { places[folder.documentId] = it }
            }
        }
    }

    private class Waiting(val document: TreeDocument, val parent: ScannedFolder?, val depth: Int)
}

/** Keeps only the folders the games are in, and the ones above those. */
private fun GameIndex.withFoldersFrom(all: List<IndexedFolder>): GameIndex {
    val isUsed = BooleanArray(all.size)
    games.forEach { game ->
        (game.parts + game.file).forEach { file ->
            var place: Int? = file.folder
            while (place != null && !isUsed[place]) {
                isUsed[place] = true
                place = all[place].parent
            }
        }
    }
    val newPlace = IntArray(all.size)
    var count = 0
    all.indices.forEach { if (isUsed[it]) newPlace[it] = count++ }
    fun GameFile.moved() = copy(folder = newPlace[folder])
    return copy(
        folders = all.filterIndexed { place, _ -> isUsed[place] }.map { it.copy(parent = it.parent?.let { above -> newPlace[above] }) },
        games = games.map { it.copy(file = it.file.moved(), parts = it.parts.map { part -> part.moved() }) },
    )
}
