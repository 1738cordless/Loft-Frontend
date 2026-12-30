package dev.cordless.loft.data.library

import dev.cordless.loft.core.storage.StorageException
import dev.cordless.loft.core.storage.TreeDocument
import dev.cordless.loft.data.catalog.SystemDef

private const val CUE = "cue"
private const val M3U = "m3u"

/** The games of one system folder. [emptyLists] are the lists with none of their files, by document id. */
internal class GroupedGames(val games: List<LibraryGame>, val emptyLists: Set<String>)

/** Turns the files of one system into games: discs and tracks go with the list that names them. */
internal class GameGrouper(
    private val system: SystemDef,
    private val authority: String,
    private val read: suspend (TreeDocument) -> ByteArray,
    private val report: (IssueKind, String) -> Unit,
) {
    private class Contents(val files: List<FoundFile>, val missing: Int, val isKnown: Boolean = true)

    private val finder = FileFinder()

    suspend fun group(folders: List<ScannedFolder>): GroupedGames {
        val playable = folders.flatMap { folder -> folder.files.filter { endingOf(it.name) in system.extensions }.map { FoundFile(it, folder) } }
            .distinctBy { it.document.id }
        val cues = playable.filter { endingOf(it.document.name) == CUE }.associate { it.document.id to contentsOf(it, ::cueFiles, CUE) }
        val playlists = playable.filter { endingOf(it.document.name) == M3U }.associate { it.document.id to contentsOf(it, ::m3uEntries, M3U) }
        val lists = cues + playlists.mapValues { (_, playlist) -> withTracks(playlist, cues) }

        val empty = lists.filterValues { it.isKnown && it.files.isEmpty() }.keys
        val inside = lists.values.flatMap { list -> list.files.map { it.document.id } }.toSet()
        val games = playable.filter { it.document.id !in inside && it.document.id !in empty }.map { gameOf(it, lists[it.document.id]) }
        return GroupedGames(games, empty)
    }

    /** A list may not hold a list of its own kind, so nothing can go round in circles. */
    private suspend fun contentsOf(list: FoundFile, parse: (ByteArray) -> List<String>?, kind: String): Contents {
        val name = list.document.name
        val entries = try {
            parse(read(list.document))
        } catch (_: StorageException) {
            null
        }
        if (entries == null) {
            report(IssueKind.PlaylistUnreadable, name)
            return Contents(emptyList(), missing = 0, isKnown = false)
        }
        if (entries.isEmpty()) report(IssueKind.PlaylistEmpty, name)
        val files = mutableListOf<FoundFile>()
        var missing = 0
        entries.forEach { entry ->
            val found = finder.find(entry, list.folder)
            val issue = when {
                found is Lookup.Outside -> IssueKind.PartOutsideFolder
                found !is Lookup.Found -> IssueKind.PartMissing
                endingOf(found.file.document.name).let { it == M3U || it == kind } -> IssueKind.PlaylistNested
                else -> { files += found.file; null }
            }
            if (issue != null) {
                missing++
                report(issue, name)
            }
        }
        return Contents(files.distinctBy { it.document.id }, missing)
    }

    private fun withTracks(playlist: Contents, cues: Map<String, Contents>): Contents {
        val discs = playlist.files.map { it to cues[it.document.id] }
        return Contents(
            discs.flatMap { (disc, tracks) -> listOf(disc) + tracks?.files.orEmpty() }.distinctBy { it.document.id },
            playlist.missing + discs.sumOf { (_, tracks) -> tracks?.missing ?: 0 },
            playlist.isKnown && discs.all { (_, tracks) -> tracks?.isKnown != false },
        )
    }

    private fun gameOf(file: FoundFile, list: Contents?) = LibraryGame(
        id = gameId(authority, file.document.id, system.id),
        systemId = system.id,
        title = titleOf(file.document.name),
        file = file.saved(),
        parts = list?.files.orEmpty().map { it.saved() },
        missingParts = list?.missing ?: 0,
        partsUnknown = list?.isKnown == false,
    )

    private fun FoundFile.saved() = GameFile(document.id, document.name, folder.place, document.size, document.modified)
}
