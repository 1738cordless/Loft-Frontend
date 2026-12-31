package dev.cordless.loft.data.library

import dev.cordless.loft.core.storage.FolderTree
import dev.cordless.loft.core.storage.StorageException
import dev.cordless.loft.core.storage.StorageProblem
import dev.cordless.loft.core.storage.TreeDocument
import dev.cordless.loft.data.catalog.NaturalOrder
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.catalog.SystemFolders
import java.util.concurrent.atomic.AtomicInteger

/** What keeps a strange folder from filling the memory or never ending. */
data class ScanLimits(
    val documents: Int = 200_000,
    /** Folders inside a system's folder. */
    val depth: Int = 12,
    /** How far under the chosen folder a system's folder may be. */
    val systemDepth: Int = 3,
    val playlistBytes: Int = 256 * 1024,
    val issues: Int = 200,
    val others: Int = 200,
    /** Folders and lists that are read at the same time. Nearly all of a scan is waiting for Android to answer. */
    val atOnce: Int = 5,
    val progressMillis: Long = 80,
)

/**
 * Reads a chosen folder once and never changes anything in it. Folders come in as fast as Android gives them,
 * but the index is put together afterwards in the order of the folders, so the same card always gives the same index.
 */
class LibraryScanner(
    private val systems: List<SystemDef>,
    private val limits: ScanLimits = ScanLimits(),
    /** Platforms the player picked for folders, by document id. */
    picked: Map<String, String> = emptyMap(),
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private val systemFolders = SystemFolders(systems)
    private val picked: Map<String, SystemDef> = picked.mapNotNull { (id, system) -> systems.firstOrNull { it.id == system }?.let { id to it } }.toMap()

    /**
     * Throws [StorageException] when the chosen folder itself can't be read. Trouble further down is
     * listed as an issue, and the games in there are taken over from [previous]. Call it from a dispatcher
     * with several threads, because reading a folder keeps one busy.
     */
    suspend fun scan(
        tree: FolderTree,
        treeUri: String,
        previous: GameIndex?,
        at: Long,
        onProgress: (ScanProgress) -> Unit = {},
    ): GameIndex = Scan(tree, treeUri, previous?.partOf(treeUri), at, onProgress).run()

    /** A folder on the way to the systems. [found] is set when it is a system's folder itself. */
    private class Explored(val document: TreeDocument, val parent: Explored?) {
        val depth: Int = if (parent == null) 0 else parent.depth + 1
        val inside = mutableListOf<Explored>()

        /** Folders in here that no system goes by. Loft may still have looked into them. */
        val unknown = mutableListOf<TreeDocument>()
        var hasFiles = false
        var found: FoundSystem? = null
        var isRefused = false
    }

    /** One system folder while it is read. */
    private class FoundSystem(val rules: SystemRules, val home: Explored, val rank: Int) {
        val top = ScannedFolder(home.document, null)
        val work = WorkCount()
        val texts = HashMap<String, ListText>()
        val folderGames = mutableListOf<FolderGame>()
        val issues = mutableListOf<ScanIssue>()

        /** From the top down, once all of them are read. */
        val folders = mutableListOf<ScannedFolder>()
        var grouped = GroupedGames(emptyList(), emptySet())

        fun report(kind: IssueKind, name: String) { issues += ScanIssue(kind, name, rules.system.id) }

        fun isAbove(folder: ScannedFolder, id: String) = generateSequence(folder) { it.parent }.any { it.document.id == id } ||
            generateSequence(home) { it.parent }.any { it.document.id == id }
    }

    private inner class Scan(
        private val tree: FolderTree,
        private val treeUri: String,
        private val previous: GameIndex?,
        private val at: Long,
        onProgress: (ScanProgress) -> Unit,
    ) {
        private val pool = ScanPool(limits.atOnce)
        private val meter = ScanMeter(limits.progressMillis, clock, onProgress)
        private val documents = AtomicInteger()
        private val found = mutableListOf<FoundSystem>()
        private var exploring = 0

        private val folders = mutableListOf<IndexedFolder>()
        private val unreadable = mutableSetOf<String>()
        private val emptyLists = mutableSetOf<String>()
        private val games = mutableListOf<LibraryGame>()
        private val issues = mutableListOf<ScanIssue>()

        suspend fun run(): GameIndex {
            val root = Explored(tree.root(), null)
            explore(root)
            pool.finish()
            // A card can be taken out halfway. Then everything after it only looked unreadable or empty.
            tree.root()
            layOut(root, parent = null)
            val listed = withKept(games.distinctBy { it.id }).sortedWith(gameOrder(systems))
            meter.end(listed.size)
            return GameIndex(
                GameIndex.SCHEMA_VERSION, treeUri, root.document.name, at, isFullScan = unreadable.isEmpty(), folders = emptyList(),
                games = listed, issues = issues.take(limits.issues), issueCount = issues.size,
                lookedFor = GameIndex.lookingFor(systems), others = othersIn(root).take(limits.others),
            ).withFoldersFrom(folders)
        }

        // Reading. These run several at a time and only touch the counter.

        /** What is in a folder, or null when it can't be opened. Throws when that is because the chosen folder is gone. */
        private suspend fun open(folder: TreeDocument): List<TreeDocument>? {
            // Handed over only when the list is whole, because half a folder must not count as read.
            val listed = ArrayList<TreeDocument>()
            try {
                tree.list(folder.id) { document ->
                    if (documents.incrementAndGet() > limits.documents) throw StorageException(StorageProblem.TooLarge)
                    if (!document.name.startsWith(".")) listed += document
                }
            } catch (e: StorageException) {
                if (e.problem == StorageProblem.TooLarge) throw e
                tree.root()
                return null
            }
            return listed
        }

        private suspend fun textOf(list: TreeDocument, kind: ListKind): ListText = try {
            kind.read(tree.read(list.id, limits.playlistBytes))
        } catch (e: StorageException) {
            if (e.problem != StorageProblem.TooLarge) tree.root()
            ListText(null)
        }

        // Finding the systems. From here on everything runs alone.

        private fun explore(folder: Explored) {
            exploring++
            pool.add(rank = 0) {
                val inside = open(folder.document);
                {
                    if (inside == null) folder.isRefused = true else look(folder, inside)
                    count(inside)
                    if (--exploring == 0) meter.begin(found.filter { it.work.known > 0 || it.top.files.isNotEmpty() }.map { it.work })
                }
            }
        }

        private fun look(folder: Explored, documents: List<TreeDocument>) {
            val inside = documents.filter { it.isFolder && !it.name.startsWith("_") }.map { it to (picked[it.id] ?: systemFolders.systemFor(it.name)) }
            val system = picked[folder.document.id] ?: systemFolders.systemFor(folder.document.name)
            if (system != null) {
                val rules = SystemRules(system)
                // "PlayStation" may be the console, or hold ps2, psp and more.
                val others = inside.mapNotNullTo(mutableSetOf()) { (_, other) -> other?.id?.takeIf { it != system.id } }
                val isGathering = folder.document.id !in picked && others.size > 1 && documents.none { !it.isFolder && rules.keep(it)?.isGame == true }
                if (!isGathering) return begin(FoundSystem(rules, folder, rank = found.size + 1), documents)
            }
            folder.hasFiles = documents.any { !it.isFolder }
            inside.forEach { (child, other) -> if (other == null && !isClosed(child.name)) folder.unknown += child }
            if (folder.depth >= limits.systemDepth) return
            // Only by name: a platform picked for one folder must not hide what is in the ones next to it.
            val hasSystems = inside.any { (child, other) -> other != null && child.id !in picked }
            inside.forEach { (child, other) ->
                val isWorthALook = other != null || isGathering(child.name) || !hasSystems && !isClosed(child.name)
                val isAbove = generateSequence(folder) { it.parent }.any { it.document.id == child.id }
                if (isWorthALook && !isAbove) Explored(child, folder).let { folder.inside += it; explore(it) }
            }
        }

        // Reading a system.

        private fun begin(system: FoundSystem, documents: List<TreeDocument>) {
            system.home.found = system
            found += system
            take(system, system.top, documents, depth = 0)
            finishIfDone(system)
        }

        private fun visit(system: FoundSystem, folder: ScannedFolder, next: (List<TreeDocument>) -> Unit) {
            system.work.known++
            pool.add(system.rank) {
                val inside = open(folder.document);
                {
                    system.work.done++
                    if (inside == null) folder.isRefused = true else next(inside)
                    count(inside, system.rules.system.id)
                    finishIfDone(system)
                }
            }
        }

        private fun take(system: FoundSystem, folder: ScannedFolder, documents: List<TreeDocument>, depth: Int) {
            val isGame = system.rules.marker.isNotEmpty() && folder.parent != null &&
                follow(system, folder, folder, documents, step = 0) { takeAll(system, folder, documents, depth) }
            if (!isGame) takeAll(system, folder, documents, depth)
        }

        private fun takeAll(system: FoundSystem, folder: ScannedFolder, documents: List<TreeDocument>, depth: Int) {
            documents.forEach { document ->
                if (!document.isFolder) {
                    val file = system.rules.keep(document) ?: return@forEach
                    folder.files += file
                    if (file.isGame) ListKind.of(file.ending)?.let { readList(system, document, it) }
                } else if (depth < limits.depth && system.rules.isLookedInto(document.name) && !system.isAbove(folder, document.id)) {
                    val child = ScannedFolder(document, folder)
                    folder.folders += child
                    visit(system, child) { inside -> take(system, child, inside, depth + 1) }
                }
            }
        }

        /**
         * Looks for the file that makes [game] one game, one folder at a time. False when it is not on the way.
         * [otherwise] is called when that only shows further down.
         */
        private fun follow(
            system: FoundSystem, game: ScannedFolder, folder: ScannedFolder, documents: List<TreeDocument>, step: Int, otherwise: () -> Unit,
        ): Boolean {
            val marker = system.rules.marker
            val isLast = step == marker.lastIndex
            val next = documents.firstOrNull { it.isFolder != isLast && fold(it.name) == marker[step] } ?: return false
            if (isLast) {
                system.folderGames += FolderGame(game, FoundFile(ScannedFile(next, endingOf(next.name), isGame = true), folder))
                return true
            }
            val child = ScannedFolder(next, folder)
            folder.folders += child
            visit(system, child) { inside ->
                if (!follow(system, game, child, inside, step + 1, otherwise)) {
                    game.folders.clear()
                    otherwise()
                }
            }
            return true
        }

        private fun readList(system: FoundSystem, list: TreeDocument, kind: ListKind) {
            system.work.known++
            pool.add(system.rank) {
                val text = textOf(list, kind);
                {
                    system.work.done++
                    system.texts[list.id] = text
                    meter.update()
                    finishIfDone(system)
                }
            }
        }

        private fun finishIfDone(system: FoundSystem) {
            if (system.work.done < system.work.known || system.work.isFinished) return
            system.work.isFinished = true
            fun add(folder: ScannedFolder) {
                folder.place = system.folders.size
                system.folders += folder
                if (folder.isRefused) system.report(IssueKind.FolderUnreadable, folder.name)
                folder.folders.forEach(::add)
            }
            add(system.top)
            system.grouped = GameGrouper(system.rules.system, tree.authority, system.texts, system::report).group(system.folders, system.folderGames)
            meter.update { copy(games = games + system.grouped.games.size) }
        }

        private fun count(inside: List<TreeDocument>?, systemId: String? = null) = meter.update {
            if (inside == null) this
            else copy(folders = folders + 1, files = files + inside.count { !it.isFolder }, systemId = systemId ?: this.systemId)
        }

        // Putting the index together.

        /** Gives every folder its place, in the order the folders were listed and not the order they were read. */
        private fun layOut(folder: Explored, parent: Int?) {
            val name = folder.document.name
            val system = folder.found
            if (system == null) {
                folders += IndexedFolder(folder.document.id, name, parent)
                val place = folders.lastIndex
                if (folder.isRefused) {
                    unreadable += folder.document.id
                    val systemId = systemFolders.systemFor(name)?.id
                    if (parent == null || systemId != null || isGathering(name) || hadGames(folder.document.id)) {
                        issues += ScanIssue(IssueKind.FolderUnreadable, name, systemId)
                    }
                }
                return folder.inside.forEach { layOut(it, place) }
            }
            val first = folders.size
            system.folders.forEach {
                folders += IndexedFolder(it.document.id, it.name, it.parent?.let { above -> first + above.place } ?: parent)
                if (it.isRefused) unreadable += it.document.id
            }
            fun GameFile.moved() = copy(folder = first + this.folder)
            system.grouped.games.mapTo(games) { game -> game.copy(file = game.file.moved(), parts = game.parts.map { it.moved() }) }
            emptyLists += system.grouped.emptyLists
            issues += system.issues
        }

        private fun holdsSystem(folder: Explored): Boolean = folder.found != null || folder.inside.any(::holdsSystem)

        /** The folders the player may want to pick a platform for. Of a branch without any system only the top is told. */
        private fun othersIn(top: Explored): List<OtherFolder> {
            val list = mutableListOf<OtherFolder>()
            fun collect(folder: Explored) {
                if (folder.found != null) return
                val seen = folder.inside.associateBy { it.document.id }
                folder.unknown.sortedWith(compareBy(NaturalOrder) { it.name }).forEach { child ->
                    val inside = seen[child.id]
                    if (inside != null && (isGathering(child.name) || holdsSystem(inside))) collect(inside) else list += OtherFolder(child.id, child.name)
                }
            }
            // Someone who picked the folder of a single platform finds it here.
            if (top.hasFiles && !holdsSystem(top)) list += OtherFolder(top.document.id, top.document.name)
            collect(top)
            return list
        }

        private fun hadGames(folderId: String) = previous?.folders?.any { it.documentId == folderId } == true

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
