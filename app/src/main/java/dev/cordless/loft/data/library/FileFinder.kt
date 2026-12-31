package dev.cordless.loft.data.library

import dev.cordless.loft.core.storage.TreeDocument
import java.text.Normalizer

/** How names are compared: case does not matter, and neither does the way an accent was typed. */
internal fun fold(name: String): String =
    (if (name.all { it.code < 128 }) name else Normalizer.normalize(name, Normalizer.Form.NFC)).lowercase()

internal fun endingOf(name: String): String = name.substringAfterLast('.', "").lowercase()

/** A file that was kept, with what is known from its name alone. */
internal class ScannedFile(val document: TreeDocument, val ending: String, val isGame: Boolean, val isBare: Boolean = false)

/** One folder of a system while it is being scanned. The system's own folder has no [parent]. */
internal class ScannedFolder(val document: TreeDocument, val parent: ScannedFolder?) {
    val name get() = document.name

    /** Where it is in the list of its system's folders. */
    var place = 0

    /** True when it could not be opened. */
    var isRefused = false
    val files = mutableListOf<ScannedFile>()
    val folders = mutableListOf<ScannedFolder>()
}

internal class FoundFile(val file: ScannedFile, val folder: ScannedFolder) {
    val document get() = file.document
}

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
    private val byName = mutableMapOf<ScannedFolder, Map<String, List<ScannedFile>>>()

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
        val alike = byName.getOrPut(folder) { folder.files.groupBy { fold(it.document.name) } }[fold(name)] ?: return null
        // Some storage tells "a" from "A". The exact name wins, and otherwise always the same one.
        val file = alike.firstOrNull { it.document.name == name } ?: alike.minBy { it.document.id }
        return FoundFile(file, folder)
    }

    private fun folderIn(folder: ScannedFolder, name: String): ScannedFolder? =
        folder.folders.firstOrNull { it.name == name } ?: folder.folders.filter { fold(it.name) == fold(name) }.minByOrNull { it.name }

    private companion object {
        /** From the top of a drive, or with an address in front. */
        val Elsewhere = Regex("""^(?:[/\\]|[A-Za-z]:[/\\]|[A-Za-z][A-Za-z0-9+.-]+:/)""")
    }
}
