package dev.cordless.loft.data.scrape

import dev.cordless.loft.core.storage.FolderTree
import dev.cordless.loft.core.storage.StorageException
import dev.cordless.loft.core.storage.StorageProblem
import dev.cordless.loft.core.storage.TreeDocument
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.library.GameFile
import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.data.library.IndexedFolder
import dev.cordless.loft.data.library.LibraryGame

val Systems = listOf(
    SystemDef("snes", "Super Nintendo", "SNES", listOf("snes", "sfc"), listOf("sfc"), 1.38f),
    SystemDef("psx", "PlayStation", "PS1", listOf("psx"), listOf("chd", "m3u"), 0.98f),
)

fun gameOf(id: String, title: String, system: String = "snes", folder: Int = 0, ending: String = "sfc", parts: List<String> = emptyList()) =
    LibraryGame(id, system, title, GameFile("doc-$id", "$title.$ending", folder, 100, 1), parts.map { GameFile("doc-$it", it, folder, 100, 1) })

fun libraryOf(vararg games: LibraryGame, folders: List<IndexedFolder> = listOf(IndexedFolder("root", "Games", null))) =
    GameIndex(1, "content://games", "Games", 1, true, folders, games.toList(), emptyList(), emptyList(), 0)

/** A folder in memory. Paths look like "snes/covers/Game.png". */
class FakeTree(private val files: Map<String, ByteArray>, private val name: String = "Media") : FolderTree {
    override val authority = "test"
    val reads = mutableListOf<String>()
    val closed = mutableSetOf<String>()

    override suspend fun root() = TreeDocument("", name, true, -1, -1)

    override suspend fun list(folderId: String, onEach: (TreeDocument) -> Unit) {
        if (folderId in closed) throw StorageException(StorageProblem.Unavailable)
        val start = if (folderId.isEmpty()) "" else "$folderId/"
        files.keys.filter { it.startsWith(start) }.map { it.removePrefix(start) }.groupBy { it.substringBefore('/') }.forEach { (name, inside) ->
            val isFolder = inside.any { '/' in it }
            onEach(TreeDocument(start + name, name, isFolder, if (isFolder) -1 else files.getValue(start + name).size.toLong(), 1))
        }
    }

    override suspend fun read(documentId: String, atMost: Int): ByteArray {
        reads += documentId
        val content = files[documentId] ?: throw StorageException(StorageProblem.Missing)
        if (content.size > atMost) throw StorageException(StorageProblem.TooLarge)
        return content
    }
}

/** Only the header of a picture, which is all that is looked at here. [mark] makes two of them different. */
fun pngOf(width: Int = 600, height: Int = 900, size: Int = 100, mark: Int = 0): ByteArray {
    val bytes = ByteArray(size)
    byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 0x49, 0x48, 0x44, 0x52).copyInto(bytes)
    for (i in 0..3) {
        bytes[16 + i] = (width ushr (24 - 8 * i)).toByte()
        bytes[20 + i] = (height ushr (24 - 8 * i)).toByte()
    }
    bytes[size - 1] = mark.toByte()
    return bytes
}

val PdfBytes = "%PDF-1.4 and some more".toByteArray()
val Mp4Bytes = byteArrayOf(0, 0, 0, 24) + "ftypisom and some more".toByteArray()

/** Android's bitmaps do nothing in unit tests, so this one keeps the content as it is. */
object KeepingConverter : PictureConverter {
    override fun convert(content: ByteArray, shape: MediaShape, longestSide: Int): ConvertedPicture = ConvertedPicture(content, shape.width, shape.height)
}

class FakeAccounts(var key: Secret? = Secret(KEY), var account: ScreenScraperAccount? = ScreenScraperAccount(Secret(USER), Secret(PASSWORD))) : ScrapeAccounts {
    override suspend fun steamGridDbKey() = key
    override suspend fun screenScraper() = account

    companion object {
        const val KEY = "made-up-key"
        const val USER = "made-up-user"
        const val PASSWORD = "made-up-password"
        const val APP_ID = "made-up-app"
        const val APP_PASSWORD = "made-up-app-password"
        val All = listOf(KEY, USER, PASSWORD, APP_ID, APP_PASSWORD)
    }
}
