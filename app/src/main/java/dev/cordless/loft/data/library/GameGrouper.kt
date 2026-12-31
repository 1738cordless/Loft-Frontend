package dev.cordless.loft.data.library

import dev.cordless.loft.data.catalog.SystemDef

/** The games of one system folder. [emptyLists] are the lists with none of their files, by document id. */
internal class GroupedGames(val games: List<LibraryGame>, val emptyLists: Set<String>)

/** A whole folder that is one game, and the file in it that says so. */
internal class FolderGame(val folder: ScannedFolder, val file: FoundFile)

/**
 * Turns the files of one system into games: discs and tracks go with the list that names them. [texts] is
 * what the lists say, by document id. Everything is read by now, so this never waits.
 */
internal class GameGrouper(
    private val system: SystemDef,
    private val authority: String,
    private val texts: Map<String, ListText>,
    private val report: (IssueKind, String) -> Unit,
) {
    private class Contents(val files: List<FoundFile>, val missing: Int, val isKnown: Boolean = true)

    private val finder = FileFinder()

    fun group(folders: List<ScannedFolder>, folderGames: List<FolderGame>): GroupedGames {
        val playable = folders.flatMap { folder -> folder.files.filter { it.isGame }.map { FoundFile(it, folder) } }.distinctBy { it.document.id }
        fun listsOf(kind: ListKind) = buildMap {
            playable.forEach { if (it.file.ending == kind.ending) contentsOf(it, kind)?.let { contents -> put(it.document.id, contents) } }
        }
        val sheets = listsOf(ListKind.Cue) + listsOf(ListKind.Gdi)
        val lists = sheets + listsOf(ListKind.M3u).mapValues { (_, playlist) -> withTracks(playlist, sheets) }

        val empty = lists.filterValues { it.isKnown && it.files.isEmpty() }.keys
        val inside = lists.values.flatMapTo(HashSet()) { list -> list.files.map { it.document.id } }
        val games = playable.filter { it.document.id !in inside && it.document.id !in empty }.mapTo(mutableListOf()) { file ->
            gameOf(file, titleFor(file), lists[file.document.id])
        }
        folderGames.mapTo(games) { gameOf(it.file, folderTitle(it.folder.name)) }
        if (system.bareFiles) packageGames(folders).mapTo(games) { gameOf(it.file, it.title) }
        return GroupedGames(games, empty)
    }

    /** Null when the file turns out to be no list, so it is a game like any other. A list may not hold a list of its own kind. */
    private fun contentsOf(list: FoundFile, kind: ListKind): Contents? {
        val name = list.document.name
        val text = texts[list.document.id] ?: ListText(null)
        if (text.entries == null) {
            if (text.isBlank) return null
            report(IssueKind.PlaylistUnreadable, name)
            return Contents(emptyList(), missing = 0, isKnown = false)
        }
        if (text.entries.isEmpty() && !text.isBlank) report(IssueKind.PlaylistEmpty, name)
        val files = mutableListOf<FoundFile>()
        // One game with ten missing tracks is one thing to put right.
        val issues = LinkedHashSet<IssueKind>()
        var missing = 0
        text.entries.forEach { entry ->
            val found = finder.find(entry, list.folder)
            issues += when {
                found is Lookup.Outside -> IssueKind.PartOutsideFolder
                found !is Lookup.Found -> IssueKind.PartMissing
                found.file.file.ending.let { it == ListKind.M3u.ending || it == kind.ending } -> IssueKind.PlaylistNested
                else -> {
                    files += found.file
                    return@forEach
                }
            }
            missing++
        }
        issues.firstOrNull()?.let { report(it, name) }
        return Contents(files.distinctBy { it.document.id }, missing)
    }

    private fun withTracks(playlist: Contents, sheets: Map<String, Contents>): Contents {
        val discs = playlist.files.map { it to sheets[it.document.id] }
        return Contents(
            discs.flatMap { (disc, tracks) -> listOf(disc) + tracks?.files.orEmpty() }.distinctBy { it.document.id },
            playlist.missing + discs.sumOf { (_, tracks) -> tracks?.missing ?: 0 },
            playlist.isKnown && discs.all { (_, tracks) -> tracks?.isKnown != false },
        )
    }

    private fun titleFor(file: FoundFile): String = when {
        isSharedName(file.document.name) && file.folder.parent != null -> folderTitle(file.folder.name)
        else -> titleOf(file.document.name, system.appFiles)
    }

    /** Some folders carry an ending as if they were a file: "Game.ps3". */
    private fun folderTitle(name: String): String = if (endingOf(name) in system.extensions) name.substringBeforeLast('.').ifEmpty { name } else name

    private fun gameOf(file: FoundFile, title: String, list: Contents? = null) = LibraryGame(
        id = gameId(authority, file.document.id, system.id),
        systemId = system.id,
        title = title,
        file = file.saved(),
        parts = list?.files.orEmpty().map { it.saved() },
        missingParts = list?.missing ?: 0,
        partsUnknown = list?.isKnown == false,
    )

    private fun FoundFile.saved() = GameFile(document.id, document.name, folder.place, document.size, document.modified)
}
