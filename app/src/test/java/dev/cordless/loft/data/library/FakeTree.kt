package dev.cordless.loft.data.library

import dev.cordless.loft.core.storage.FolderGrants
import dev.cordless.loft.core.storage.FolderTree
import dev.cordless.loft.core.storage.GrantResult
import dev.cordless.loft.core.storage.StorageException
import dev.cordless.loft.core.storage.StorageProblem
import dev.cordless.loft.core.storage.TreeDocument
import dev.cordless.loft.data.catalog.SystemDef
import kotlinx.coroutines.yield

const val TREE = "content://test.documents/tree/one"
const val OTHER_TREE = "content://test.documents/tree/two"

fun system(id: String, vararg extensions: String, folders: List<String> = listOf(id)) =
    SystemDef(id, id.uppercase(), id, folders, extensions.toList(), coverAspect = 1f)

val Systems = listOf(
    system("nes", "nes", "zip", folders = listOf("nes", "famicom")),
    system("psx", "chd", "cue", "m3u", "iso"),
    system("ps2", "iso", "chd"),
    system("megacd", "cue", "bin", "chd"),
)

/** A pretend folder, described by paths. No name in it belongs to a real game. */
class FakeTree(rootName: String = "Games", override val authority: String = "test.documents") : FolderTree {
    private class Node(val document: TreeDocument, val content: ByteArray?) {
        val children = mutableListOf<Node>()
    }

    private val root = Node(TreeDocument("root", rootName, isFolder = true, size = 0, modified = 0), null)
    private val nodes = mutableMapOf("root" to root)

    /** What fails, by document id. */
    val failures = mutableMapOf<String, StorageProblem>()
    val listed = mutableListOf<String>()
    val read = mutableListOf<String>()
    var beforeList: suspend (String) -> Unit = {}
    var beforeRead: suspend (String) -> Unit = {}

    private fun parentOf(path: String): Node {
        val parent = path.substringBeforeLast('/', "")
        return if (parent.isEmpty()) root else nodes[parent] ?: folder(parent)
    }

    private fun folder(path: String): Node {
        val node = Node(TreeDocument(path, path.substringAfterLast('/'), isFolder = true, size = 0, modified = 0), null)
        parentOf(path).children += node
        nodes[path] = node
        return node
    }

    fun folders(vararg paths: String) = apply { paths.forEach { nodes[it] ?: folder(it) } }

    fun files(vararg paths: String) = apply { paths.forEach { file(it, ByteArray(0)) } }

    fun text(path: String, content: String) = file(path, content.toByteArray())

    fun file(path: String, content: ByteArray, id: String = path) = apply {
        val node = Node(TreeDocument(id, path.substringAfterLast('/'), isFolder = false, size = content.size.toLong(), modified = 7), content)
        parentOf(path).children += node
        nodes[id] = node
    }

    /** Puts a folder that already exists inside another one as well. */
    fun link(folder: String, inside: String) = apply { nodes.getValue(inside).children += nodes.getValue(folder) }

    fun remove(path: String) = apply {
        val node = nodes.remove(path)!!
        parentOf(path).children -= node
    }

    /** Everything in it, so a test can prove that a scan changed nothing. */
    fun snapshot(): List<Pair<TreeDocument, List<Byte>?>> = nodes.values.map { it.document to it.content?.toList() }

    override suspend fun root(): TreeDocument {
        failures["root"]?.let { throw StorageException(it) }
        return root.document
    }

    override suspend fun list(folderId: String, onEach: (TreeDocument) -> Unit) {
        yield()
        beforeList(folderId)
        listed += folderId
        failures[folderId]?.let { throw StorageException(it) }
        nodes.getValue(folderId).children.toList().forEach { onEach(it.document) }
    }

    override suspend fun read(documentId: String, atMost: Int): ByteArray {
        beforeRead(documentId)
        read += documentId
        failures[documentId]?.let { throw StorageException(it) }
        val content = nodes.getValue(documentId).content!!
        if (content.size > atMost) throw StorageException(StorageProblem.TooLarge)
        return content
    }
}

class FakeGrants : FolderGrants {
    val held = mutableSetOf<String>()
    var answer = GrantResult.Kept

    override fun take(treeUri: String, returnedFlags: Int): GrantResult {
        if (answer == GrantResult.Kept) held += treeUri
        return answer
    }

    override fun isHeld(treeUri: String) = treeUri in held
    override fun release(treeUri: String) { held -= treeUri }
}
