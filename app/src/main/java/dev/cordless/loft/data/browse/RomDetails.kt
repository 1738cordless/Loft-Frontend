package dev.cordless.loft.data.browse

import dev.cordless.loft.data.library.GameFile
import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.data.library.isShortcut
import dev.cordless.loft.data.library.titleIdOf
import dev.cordless.loft.data.scrape.CleanName
import dev.cordless.loft.data.scrape.cleanName

/** Everything Loft can say about one game's file, for the ROM details page. Null means not known: leave the row out. */
data class RomDetails(
    val gameId: String,
    val systemId: String,
    val title: String,
    val fileName: String,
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
    /** The file is a shortcut from an emulator that keeps the game itself, so there is no size to show. */
    val isShortcut: Boolean,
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
)

/** Null when the game is no longer in the library. [now] keeps a wrong clock from showing a day in the future. */
fun romDetails(index: GameIndex, facts: GameFacts, gameId: String, now: Long): RomDetails? {
    val game = index.game(gameId) ?: return null
    val isShortcut = isShortcut(game.file.name)
    val files = listOf(game.file) + game.parts
    val isSizeKnown = !isShortcut && !game.partsUnknown && files.all { it.size >= 0 }
    val play = facts.plays.of(gameId)
    return RomDetails(
        gameId = gameId,
        systemId = game.systemId,
        title = game.title,
        fileName = game.file.name,
        format = game.file.name.substringAfterLast('.', "").uppercase().ifEmpty { null },
        folders = generateSequence(index.folders.getOrNull(game.file.folder)) { folder -> folder.parent?.let(index.folders::getOrNull) }
            .map { it.name }.toList().asReversed(),
        size = if (isSizeKnown) files.sumOf { it.size } else null,
        modified = game.file.modified.takeIf { it > 0 },
        parts = game.parts,
        missingParts = game.missingParts,
        isShortcut = isShortcut,
        titleId = titleIdOf(game.file.name),
        name = cleanName(game.file.name.substringBeforeLast('.')),
        addedAt = facts.added.addedAt(gameId),
        timesPlayed = play.times,
        played = play.played,
        lastPlayed = play.lastPlayedBy(now).takeIf { it > 0 },
        isFavourite = facts.isFavourite(game),
        isHidden = facts.isHidden(game),
    )
}
