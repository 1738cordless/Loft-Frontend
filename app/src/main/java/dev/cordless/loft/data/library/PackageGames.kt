package dev.cordless.loft.data.library

import dev.cordless.loft.data.catalog.folderKey

/** What the eight-digit folders of an Xbox 360 package hold: games of some kind. */
private val gamePackages = hashSetOf("00004000", "00005000", "00007000", "00070000", "00080000", "000a0000", "000d0000", "000e0000", "02000000")

/** And what is no game: saves, extra content, profiles, pictures, themes, updates, trailers and licences. */
private val otherPackages = hashSetOf(
    "00000001", "00000002", "00000003", "00002000", "00009000", "00010000", "00020000", "00030000", "00040000", "00050000", "00060000",
    "00090000", "000b0000", "000c0000", "000f0000",
)

/** Folders that say what kind of games are in them, which is no name for a game. */
private val kinds = hashSetOf("content", "xbla", "arcade", "xboxlivearcade", "god", "gamesondemand", "digital", "games", "roms")

private const val TITLE_ID = 8
private const val LONG = 16

private fun isHex(name: String) = name.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }

/** The shortest is a title id. Anything shorter could be a word or a year. */
internal fun isLongNumber(name: String): Boolean = name.length >= TITLE_ID && isHex(name)

private fun isNumberFolder(name: String) = (name.length == TITLE_ID || name.length >= LONG) && isHex(name)

/** Folders of a package that hold no game, and the pieces that lie next to a game's own file. */
internal fun isLeftOutPackage(folderName: String): Boolean =
    folderName.lowercase() in otherPackages || folderName.endsWith(".data", ignoreCase = true) && isLongNumber(folderName.dropLast(".data".length))

internal class NamedFile(val file: FoundFile, val title: String)

/**
 * Games that are files without an ending. A package is one game however many files it has, and it is called
 * what the folder around it is called, unless that folder has several packages.
 */
internal fun packageGames(folders: List<ScannedFolder>): List<NamedFile> {
    class Candidate(val file: FoundFile, val home: ScannedFolder)

    val candidates = mutableListOf<Candidate>()
    val packages = LinkedHashMap<ScannedFolder, MutableList<FoundFile>>()
    folders.forEach { folder ->
        val isInside = folder.name.lowercase() in gamePackages && folder.parent != null
        val files = folder.files.filter { it.isBare && (isInside || it.document.name.length >= LONG) }.map { FoundFile(it, folder) }
        val home = if (isInside) folder.parent!! else folder
        when {
            files.isEmpty() -> Unit
            home.parent != null && (isInside || isNumberFolder(home.name)) -> packages.getOrPut(home) { mutableListOf() } += files
            else -> files.mapTo(candidates) { Candidate(it, home) }
        }
    }
    packages.forEach { (home, files) ->
        candidates += Candidate(files.sortedWith(compareByDescending<FoundFile> { it.document.size }.thenBy { it.document.name }).first(), home)
    }
    val namedBy = candidates.associateWith { nameFolder(it.home) }
    val uses = namedBy.values.groupingBy { it }.eachCount()
    return candidates.map { candidate ->
        val folder = namedBy[candidate]
        val number = generateSequence(candidate.home) { it.parent }.firstOrNull { it.parent != null && it.name.length == TITLE_ID && isHex(it.name) }
        NamedFile(candidate.file, if (folder != null && uses[folder] == 1) folder.name else number?.name ?: candidate.file.document.name)
    }
}

/** The nearest folder with a name for people. The system's own folder does not count. */
private fun nameFolder(home: ScannedFolder): ScannedFolder? =
    generateSequence(home) { it.parent }.firstOrNull { it.parent != null && !isNumberFolder(it.name) && folderKey(it.name) !in kinds }
