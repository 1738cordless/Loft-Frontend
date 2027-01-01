package dev.cordless.loft.data.library

import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.catalog.SystemEntry
import kotlinx.serialization.Serializable
import java.security.MessageDigest

/** Everything the last good scan found. It is replaced as a whole and never changed. */
@Serializable
data class GameIndex(
    val schemaVersion: Int,
    val treeUri: String,
    val folderName: String,
    val scannedAt: Long,
    /** False when a folder could not be opened. Its games are kept from the scan before, marked unconfirmed. */
    val isFullScan: Boolean,
    /** Only folders that hold a listed file, and the folders above them. */
    val folders: List<IndexedFolder>,
    /** In catalog order, and by title within a system. */
    val games: List<LibraryGame>,
    /** Always empty now: a folder that is not for a system is nobody's trouble. Older saved files still have some. */
    val unknownFolders: List<UnknownFolder> = emptyList(),
    /** The first issues. [issueCount] is how many there were. */
    val issues: List<ScanIssue> = emptyList(),
    val issueCount: Int = 0,
    /** Games whose file has another name or place since the scan before: old id to new id. */
    val moves: Map<String, String> = emptyMap(),
    /** What Loft was looking for in this scan, from [lookingFor]. Files saved before this was kept have 0. */
    val lookedFor: Int = 0,
    /** The folders after the first one. See [sources]. */
    val more: List<LibraryFolder> = emptyList(),
    /** Folders where platforms are expected that have no platform. The player can pick one for them. */
    val others: List<OtherFolder> = emptyList(),
) {
    private val bySystem by lazy { games.groupBy { it.systemId } }
    private val byId by lazy { games.associateBy { it.id } }

    /** Games per system id. Systems without games are left out. */
    val counts: Map<String, Int> by lazy { bySystem.mapValues { it.value.size } }

    fun gamesOf(systemId: String): List<LibraryGame> = bySystem[systemId].orEmpty()
    fun game(id: String): LibraryGame? = byId[id]

    /** For something that points at one game, such as a pin on Home. */
    fun currentId(id: String): String = moves[id] ?: id

    fun launchReference(gameId: String): LaunchReference? = game(gameId)?.let { game ->
        LaunchReference(treeOf(game.file), game.file.documentId, game.file.name, game.parts.map { it.documentId }, game.isComplete)
    }

    /** The same shape the browser already draws, for systems that have games. [hidden] are game ids to leave out. */
    fun entriesFor(systems: List<SystemDef>, hidden: Set<String> = emptySet()): List<SystemEntry> = systems.mapNotNull { system ->
        val games = gamesOf(system.id).filter { it.id !in hidden }.map { Game(it.id, it.systemId, it.title) }
        if (games.isEmpty()) null else SystemEntry(system, games, isSample = false)
    }

    companion object {
        const val SCHEMA_VERSION = 1

        /** Raise this when the scanner itself starts to find files it used to pass over. */
        private const val SCAN_RULES = 1

        /** Another number as soon as Loft knows other systems, folders or file types. It is the same after every start. */
        fun lookingFor(systems: List<SystemDef>): Int = (systems.map { listOf(it.id) + it.folders + it.extensions } to SCAN_RULES).hashCode()
    }
}

/**
 * [parent] is a place in [GameIndex.folders]. A chosen folder has none. If it is not the first chosen one, then
 * [treeUri] says which.
 */
@Serializable
data class IndexedFolder(val documentId: String, val name: String, val parent: Int?, val treeUri: String? = null)

@Serializable
data class LibraryGame(
    /** Stays the same for as long as the file keeps its place. See [gameId]. */
    val id: String,
    val systemId: String,
    /** The name from [titleOf] or the folder. In a browsing view this may be the player's display name. */
    val title: String,
    /** What an emulator should open: the playlist, the cue sheet or the game itself. */
    val file: GameFile,
    /** The discs and tracks [file] points to. They are not listed as games of their own. */
    val parts: List<GameFile> = emptyList(),
    val missingParts: Int = 0,
    /** True when [file] is a list that could not be read, so what belongs to it is not known. */
    val partsUnknown: Boolean = false,
    /** True when its folder could not be opened, so this is what the scan before knew. */
    val isUnconfirmed: Boolean = false,
    /** Only in a renamed browsing copy. Folder games need this for metadata: the file inside is often just PARAM.SFO. */
    @kotlinx.serialization.Transient val scannedTitle: String? = null,
) {
    val isComplete get() = missingParts == 0 && !partsUnknown
}

/** [folder] is a place in [GameIndex.folders]. [size] and [modified] are -1 when unknown. */
@Serializable
data class GameFile(val documentId: String, val name: String, val folder: Int, val size: Long, val modified: Long)

/** A folder Loft has no platform for. [treeUri] is null in the first chosen folder. */
@Serializable
data class OtherFolder(val documentId: String, val name: String, val treeUri: String? = null)

/** Only in files saved by older versions. See [GameIndex.unknownFolders]. */
@Serializable
data class UnknownFolder(val documentId: String, val name: String, val files: Int)

@Serializable
enum class IssueKind {
    /** Android would not open a folder that may have games in it. */
    FolderUnreadable,

    /** No longer told, because the player can do nothing about it. Older saved files still have some. */
    FolderRepeated,

    /** No longer told, for the same reason. */
    FolderTooDeep,
    PlaylistUnreadable,

    /** A cue sheet with text in it that names no file. */
    PlaylistEmpty,
    PlaylistNested,
    PartMissing,
    PartOutsideFolder,
    ;

    /** True when the player can do something about it. */
    val isWorthTelling get() = this != FolderRepeated && this != FolderTooDeep
}

/** Something the player can put right, once per list or folder. [name] is the file or folder it is about, for the screen and never for the log. */
@Serializable
data class ScanIssue(val kind: IssueKind, val name: String, val systemId: String? = null, val treeUri: String? = null)

/**
 * What the launcher needs. `documentUri(treeUri, documentId)` makes the address to open. Permission to
 * read has to be given for [partIds] as well, or an emulator can open a list but not its discs.
 */
data class LaunchReference(
    val treeUri: String,
    val documentId: String,
    val fileName: String,
    val partIds: List<String>,
    val isComplete: Boolean,
)

/**
 * Made from what the provider calls the document, and the system. Titles, order and the folder that was
 * picked play no part, so favourites and play time can hang on to it. [GameIndex.moves] says when it changed.
 */
fun gameId(authority: String, documentId: String, systemId: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    // Each part says how long it is, so "a" + "bc" can never equal "ab" + "c".
    listOf(authority, documentId, systemId).forEach {
        val bytes = it.toByteArray()
        digest.update("${bytes.size}:".toByteArray())
        digest.update(bytes)
    }
    return digest.digest().take(ID_BYTES).joinToString("") { "%02x".format(it) }
}

private const val ID_BYTES = 16