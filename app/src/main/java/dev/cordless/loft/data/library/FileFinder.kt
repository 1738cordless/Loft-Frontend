package dev.cordless.loft.data.library

import dev.cordless.loft.core.storage.TreeDocument
import java.text.Normalizer

/** How names are compared: case does not matter, and neither does the way an accent was typed. */
internal fun fold(name: String): String = Normalizer.normalize(name, Normalizer.Form.NFC).lowercase()

internal fun endingOf(name: String): String = name.substringAfterLast('.', "").lowercase()

/** One folder of a system while it is being scanned. [place] is where it is in the folder list. */
internal class ScannedFolder(val place: Int, val name: String, val parent: ScannedFolder?) {
    val files = mutableListOf<TreeDocument>()
    val folders = mutableListOf<ScannedFolder>()
}

internal class FoundFile(val document: TreeDocument, val folder: ScannedFolder)

internal sealed interface Lookup {
    data class Found(val file: FoundFile) : Lookup
    data object Missing : Lookup

    /** It names a place outside the system's folder, on another device or on the internet. */
    data object Outside : Lookup
}

/**
 * Finds what a playlist or cue sheet names. It only ever looks among files that were already listed, and
 * never builds an address out of the text, so no text can lead it out of the chosen folder.
 */
internal class FileFinder {
    private val byName = mutableMapOf<ScannedFolder, Map<String, List<TreeDocument>>>()

    fun find(text: String, from: ScannedFolder): Lookup {
        fileIn(from, text)?.let { return Lookup.Found(it) }
        if (Elsewhere.containsMatchIn(text)) return Lookup.Outside
        val steps = text.split('/', '\\').filter { it.isNotEmpty() && it != "." }
        var folder = from
        steps.dropLast(1).forEach { step ->
            folder = if (step == "..") folder.parent ?: return Lookup.Outside else folderIn(folder, step) ?: return Lookup.Missing
        }
        return steps.lastOrNull()?.let { fileIn(folder, it) }?.let { Lookup.Found(it) } ?: Lookup.Missing
    }

    private fun fileIn(folder: ScannedFolder, name: String): FoundFile? {
        val alike = byName.getOrPut(folder) { folder.files.groupBy { fold(it.name) } }[fold(name)] ?: return null
        // Some storage tells "a" from "A". The exact name wins, and otherwise always the same one.
        val file = alike.firstOrNull { it.name == name } ?: alike.minBy { it.id }
        return FoundFile(file, folder)
    }

    private fun folderIn(folder: ScannedFolder, name: String): ScannedFolder? =
        folder.folders.firstOrNull { it.name == name } ?: folder.folders.filter { fold(it.name) == fold(name) }.minByOrNull { it.name }

    private companion object {
        /** From the top of a drive, or with an address in front. */
        val Elsewhere = Regex("""^(?:[/\\]|[A-Za-z]:[/\\]|[A-Za-z][A-Za-z0-9+.-]+:/)""")
    }
}
