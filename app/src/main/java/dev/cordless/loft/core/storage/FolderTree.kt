package dev.cordless.loft.core.storage

import java.io.IOException

/**
 * One file or folder, as its provider describes it. [id] is the provider's own name for it, not a path.
 * [size] and [modified] are -1 when the provider does not say.
 */
data class TreeDocument(val id: String, val name: String, val isFolder: Boolean, val size: Long, val modified: Long)

/**
 * A folder the player picked, and everything under it. There is no way to change anything through it.
 * Every function throws [StorageException] when the folder can't answer.
 */
interface FolderTree {
    /** Which app answers for this folder. Document ids only mean something together with it. */
    val authority: String

    suspend fun root(): TreeDocument

    /** Hands over what is directly inside a folder, one by one, so a huge folder is never held twice. */
    suspend fun list(folderId: String, onEach: (TreeDocument) -> Unit)

    /** The content of a small file. A file larger than [atMost] bytes is [StorageProblem.TooLarge]. */
    suspend fun read(documentId: String, atMost: Int): ByteArray
}

enum class StorageProblem { AccessLost, Missing, Unavailable, TooLarge }

/** Carries no name, address or original message, so it is always safe to log. */
class StorageException(val problem: StorageProblem) : IOException(problem.name)

enum class GrantResult {
    Kept,
    NotAFolder,

    /** The picker's answer did not include reading. */
    NoReadAccess,

    /** Android would let Loft read now, but not after a restart. */
    NotKept,
}

/** Loft's lasting permission to read folders the player picked. Reading is the only thing it ever asks for. */
interface FolderGrants {
    fun take(treeUri: String, returnedFlags: Int): GrantResult
    fun isHeld(treeUri: String): Boolean
    fun release(treeUri: String)
}
