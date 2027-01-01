package dev.cordless.loft.data.browse

import dev.cordless.loft.data.emulators.extensionOf
import dev.cordless.loft.data.emulators.shortcutEndings
import dev.cordless.loft.data.library.GameFile
import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.data.library.isInstalledApp
import dev.cordless.loft.data.library.isShortcut
import dev.cordless.loft.data.library.titleIdOf
import dev.cordless.loft.data.scrape.CleanName
import dev.cordless.loft.data.scrape.cleanName

/** The ending of the file that is one folder further in than the game it stands for. */
private const val FOLDER_GAME = "sfo"

/** The file at the top of a game that is a folder. */
private const val FOLDER_PROGRAM = "default.xex"

/** What stands behind an entry. Only a [File] has a size worth showing. */
enum class EntryKind {
    File,

    /** A small file that stands for a game an emulator or another app keeps itself. */
    Shortcut,

    /** A whole folder is the game. */
    Folder,

    /** An Android app, with or without a file that names it. */
    App,
}

/** Everything Loft can say about one game's file, for the ROM details page. Null means not known: leave the row out. */
data class RomDetails(
    val gameId: String,
    val systemId: String,
    val title: String,
    /** Empty for an app without a file. For a game that is a folder it is the folder's name. */
    val fileName: String,
    val kind: EntryKind,
    /** The ending in capitals, such as CHD. */
    val format: String?,
    /** From the folder the player chose down to the one the file is in. */
    val folders: List<String>,
    /** In bytes, with all discs and tracks. */
    val size: Long?,
    /** When the file was last changed. */
    val modified: Long?,
    /** The discs and tracks that belong to it. */
    val parts: List<GameFile>,
    val missingParts: Int,
    val titleId: String?,
    /** Regions, languages, version, disc and the like, read from the file's name. */
    val name: CleanName,
    val addedAt: Long?,
    val timesPlayed: Int,
    /** Milliseconds. */
    val played: Long,
    val lastPlayed: Long?,
    val isFavourite: Boolean,
    val isHidden: Boolean,
) {
    val isShortcut get() = kind == EntryKind.Shortcut
}

/**
 * Null when the game is no longer in the library. [now] keeps a wrong clock from showing a day in the future. [isApp]
 * is for a file that names an Android app, which only its system can tell.
 */
fun romDetails(index: GameIndex, facts: GameFacts, gameId: String, now: Long, isApp: Boolean = false): RomDetails? {
    val game = index.game(gameId) ?: return null
    val ending = extensionOf(game.file.name)
    val kind = when {
        isApp || game.isInstalledApp -> EntryKind.App
        ending == FOLDER_GAME || game.file.name.equals(FOLDER_PROGRAM, ignoreCase = true) -> EntryKind.Folder
        ending in shortcutEndings || isShortcut(game.file.name) -> EntryKind.Shortcut
        else -> EntryKind.File
    }
    val inside = generateSequence(index.folders.getOrNull(game.file.folder)) { folder -> folder.parent?.let(index.folders::getOrNull) }
        .map { it.name }.toList().asReversed()
    // The file Loft found is one folder further in than the game.
    val folders = if (ending == FOLDER_GAME) inside.dropLast(1) else inside
    val files = listOf(game.file) + game.parts
    val isSizeKnown = kind == EntryKind.File && !game.partsUnknown && files.all { it.size >= 0 }
    val play = facts.plays.of(gameId)
    return RomDetails(
        gameId = gameId,
        systemId = game.systemId,
        title = game.title,
        fileName = when {
            game.isInstalledApp -> ""
            kind == EntryKind.Folder -> folders.lastOrNull().orEmpty()
            else -> game.file.name
        },
        kind = kind,
        format = ending.uppercase().ifEmpty { null },
        folders = folders,
        size = if (isSizeKnown) files.sumOf { it.size } else null,
        modified = game.file.modified.takeIf { it > 0 },
        parts = game.parts,
        missingParts = game.missingParts,
        titleId = titleIdOf(game.file.name),
        name = cleanName(if (kind == EntryKind.Folder || game.isInstalledApp) game.scannedTitle ?: game.title else game.file.name.substringBeforeLast('.')),
        addedAt = facts.added.addedAt(gameId),
        timesPlayed = play.times,
        played = play.played,
        lastPlayed = play.lastPlayedBy(now).takeIf { it > 0 },
        isFavourite = facts.isFavourite(game),
        isHidden = facts.isHidden(game),
    )
}
