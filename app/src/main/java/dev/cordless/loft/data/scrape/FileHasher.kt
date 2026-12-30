package dev.cordless.loft.data.scrape

import dev.cordless.loft.core.storage.FolderTree
import dev.cordless.loft.core.storage.StorageException
import dev.cordless.loft.data.library.LibraryGame
import java.security.MessageDigest
import java.util.zip.CRC32

interface FileHasher {
    /** Null when the file is too large, packed or can't be read. */
    suspend fun hash(game: LibraryGame): FileHash?
}

/** Reads the whole file, so only small ones: hashing a disc takes minutes and drains the battery. */
class TreeFileHasher(private val tree: FolderTree) : FileHasher {
    override suspend fun hash(game: LibraryGame): FileHash? {
        val ending = game.file.name.substringAfterLast('.', "").lowercase()
        // Providers know the game inside, not the archive around it. A playlist is not a game at all.
        if (ending in setOf("zip", "7z", "m3u", "cue") || game.file.size !in 1..MOST_BYTES) return null
        val content = try {
            tree.read(game.file.documentId, MOST_BYTES.toInt())
        } catch (_: StorageException) {
            return null
        }
        return hashOf(content)
    }

    private companion object {
        const val MOST_BYTES = 64L * 1024 * 1024
    }
}

internal fun hashOf(content: ByteArray): FileHash {
    fun digest(name: String) = MessageDigest.getInstance(name).digest(content).joinToString("") { "%02x".format(it) }
    val crc = CRC32().apply { update(content) }.value
    return FileHash("%08X".format(crc), digest("MD5"), digest("SHA-1"), content.size.toLong())
}
