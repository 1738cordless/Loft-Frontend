package dev.cordless.loft.data.library

import dev.cordless.loft.core.storage.replaceFile
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.File
import java.io.IOException

/** A folder the player picked. [name] is empty until it has been read once. */
@Serializable
data class LibraryFolder(val treeUri: String, val name: String)

/** [current] is where the index came from. [pending] was picked but has not been scanned to the end yet. */
@Serializable
data class LibraryFolders(val current: LibraryFolder? = null, val pending: LibraryFolder? = null)

/**
 * Where the index lives between starts. Loading gives null when nothing was saved and throws
 * [IOException] when it can't be read. Saving must replace everything or nothing.
 */
interface LibraryStore {
    fun loadIndex(): GameIndex?
    fun loadFolders(): LibraryFolders?
    fun saveIndex(index: GameIndex)
    fun saveFolders(folders: LibraryFolders)
}

/** Two small documents in Loft's own storage. */
@OptIn(ExperimentalSerializationApi::class)
class FileLibraryStore(private val folder: File) : LibraryStore {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun loadIndex(): GameIndex? = load(INDEX, GameIndex.serializer())?.also { index ->
        val places = index.folders.indices
        val isWhole = index.schemaVersion == GameIndex.SCHEMA_VERSION &&
            index.folders.withIndex().all { (place, folder) -> folder.parent == null || folder.parent in 0 until place } &&
            index.games.all { game -> game.file.folder in places && game.parts.all { it.folder in places } }
        if (!isWhole) throw IOException("The saved index does not fit this version")
    }?.withoutOldNotes()

    /** Older versions also wrote down what the player can do nothing about. */
    private fun GameIndex.withoutOldNotes(): GameIndex {
        val told = issues.filter { it.kind.isWorthTelling }
        if (unknownFolders.isEmpty() && told.size == issues.size) return this
        return copy(unknownFolders = emptyList(), issues = told, issueCount = maxOf(told.size, issueCount - (issues.size - told.size)))
    }

    override fun loadFolders(): LibraryFolders? = load(FOLDERS, LibraryFolders.serializer())
    override fun saveIndex(index: GameIndex) = save(INDEX, GameIndex.serializer(), index)
    override fun saveFolders(folders: LibraryFolders) = save(FOLDERS, LibraryFolders.serializer(), folders)

    private fun <T> load(name: String, shape: KSerializer<T>): T? {
        val file = folder.resolve(name)
        if (!file.exists()) return null
        return try {
            file.inputStream().buffered().use { json.decodeFromStream(shape, it) }
        } catch (_: SerializationException) {
            // The original message quotes the file, and that has names in it.
            throw IOException("Damaged")
        }
    }

    private fun <T> save(name: String, shape: KSerializer<T>, value: T) =
        replaceFile(folder.resolve(name)) { json.encodeToStream(shape, value, it) }

    companion object {
        const val INDEX = "index.json"
        const val FOLDERS = "folders.json"
    }
}
