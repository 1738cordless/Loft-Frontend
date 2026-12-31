package dev.cordless.loft.data.library

import dev.cordless.loft.data.catalog.NaturalOrder
import dev.cordless.loft.data.catalog.SystemDef

/*
 * One library from several folders. Every folder is scanned on its own, and what was found is joined into one
 * index. An index from the time of a single folder is already one of these, so it opens unchanged.
 */

/** All folders the games came from, in the player's order. */
val GameIndex.sources: List<LibraryFolder> get() = listOf(LibraryFolder(treeUri, folderName)) + more

/** The picked folder [file] is in. Access was given for that one, so it has to be part of the address. */
internal fun GameIndex.treeOf(file: GameFile): String {
    var folder = folders.getOrNull(file.folder)
    while (true) folder = folder?.parent?.let(folders::getOrNull) ?: break
    return folder?.treeUri ?: treeUri
}

/** What came from one of the folders, as if it had been the only one. Null when it is not one of them. */
internal fun GameIndex.partOf(uri: String): GameIndex? {
    val source = sources.firstOrNull { it.treeUri == uri } ?: return null
    if (more.isEmpty()) return this
    val isMine = BooleanArray(folders.size)
    val places = IntArray(folders.size)
    var count = 0
    folders.forEachIndexed { place, folder ->
        isMine[place] = folder.parent?.let { isMine[it] } ?: ((folder.treeUri ?: treeUri) == uri)
        if (isMine[place]) places[place] = count++
    }
    fun GameFile.moved() = copy(folder = places[folder])
    val told = issues.filter { (it.treeUri ?: treeUri) == uri }.map { it.copy(treeUri = null) }
    return copy(
        treeUri = uri, folderName = source.name, more = emptyList(),
        folders = folders.filterIndexed { place, _ -> isMine[place] }.map { it.copy(parent = it.parent?.let { above -> places[above] }, treeUri = null) },
        games = games.filter { isMine[it.file.folder] }.map { game -> game.copy(file = game.file.moved(), parts = game.parts.map { it.moved() }) },
        issues = told, issueCount = told.size, moves = emptyMap(),
        others = others.filter { (it.treeUri ?: treeUri) == uri }.map { it.copy(treeUri = null) },
    )
}

/** Puts [parts], each from one folder, together. A file that two of the folders have in them is listed once. */
internal fun joined(parts: List<GameIndex>, order: Comparator<LibraryGame>): GameIndex {
    val first = parts.first()
    if (parts.size == 1) return first
    val folders = mutableListOf<IndexedFolder>()
    val games = LinkedHashMap<String, LibraryGame>()
    parts.forEachIndexed { number, part ->
        val base = folders.size
        val tree = part.treeUri.takeIf { number > 0 }
        part.folders.mapTo(folders) { it.copy(parent = it.parent?.plus(base), treeUri = tree.takeIf { _ -> it.parent == null }) }
        fun GameFile.moved() = copy(folder = folder + base)
        part.games.forEach { game -> games.getOrPut(game.id) { game.copy(file = game.file.moved(), parts = game.parts.map { it.moved() }) } }
    }
    fun <T> all(pick: (GameIndex) -> List<T>, mark: (T, String?) -> T) =
        parts.flatMapIndexed { number, part -> pick(part).map { mark(it, part.treeUri.takeIf { number > 0 }) } }
    return first.copy(
        scannedAt = parts.maxOf { it.scannedAt },
        isFullScan = parts.all { it.isFullScan },
        folders = folders,
        games = games.values.sortedWith(order),
        issues = all(GameIndex::issues) { issue, tree -> issue.copy(treeUri = tree) },
        issueCount = parts.sumOf { it.issueCount },
        moves = emptyMap(),
        // One folder that was not looked at again means the next start has to look.
        lookedFor = parts.map { it.lookedFor }.distinct().singleOrNull() ?: 0,
        more = parts.drop(1).map { LibraryFolder(it.treeUri, it.folderName) },
        others = all(GameIndex::others) { other, tree -> other.copy(treeUri = tree) },
    )
}

/** A folder that is out of reach. Its games stay, marked as not seen this time. */
internal fun GameIndex.unseen(): GameIndex =
    copy(isFullScan = false, games = games.map { if (it.isUnconfirmed) it else it.copy(isUnconfirmed = true) })

/** Stands for a folder that has never been read to the end. */
internal fun emptyPart(folder: LibraryFolder) = GameIndex(
    GameIndex.SCHEMA_VERSION, folder.treeUri, folder.name, scannedAt = 0, isFullScan = false, folders = emptyList(), games = emptyList(),
)

/** In catalog order, and by title within a system. */
internal fun gameOrder(systems: List<SystemDef>): Comparator<LibraryGame> {
    val places = systems.withIndex().associate { (place, system) -> system.id to place }
    return compareBy<LibraryGame> { places[it.systemId] }.thenBy(NaturalOrder) { it.title }.thenBy { it.id }
}
