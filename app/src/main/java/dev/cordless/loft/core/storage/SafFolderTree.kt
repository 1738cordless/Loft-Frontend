package dev.cordless.loft.core.storage

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.OperationCanceledException
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.net.toUri
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine

private val Columns = arrayOf(
    Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
    Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED,
)
private val ColumnsWithFlags = Columns + Document.COLUMN_FLAGS

/** Android's own provider for internal storage and cards. It only has real files. */
private const val DEVICE_STORAGE = "com.android.externalstorage.documents"

/** A folder from Android's own folder picker. Call it from a background thread. */
class SafFolderTree(private val resolver: ContentResolver, private val tree: Uri) : FolderTree {
    override val authority: String = tree.authority.orEmpty()

    // To fill in the flags, Android checks every single file. They are only needed for files that live in a cloud.
    private val hasFlags = authority != DEVICE_STORAGE

    override suspend fun root(): TreeDocument {
        var root: TreeDocument? = null
        val address = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        rows(address) { root = it }
        return root?.takeIf { it.isFolder } ?: throw StorageException(StorageProblem.Missing)
    }

    override suspend fun list(folderId: String, onEach: (TreeDocument) -> Unit) =
        rows(DocumentsContract.buildChildDocumentsUriUsingTree(tree, folderId), onEach)

    private suspend fun rows(address: Uri, onEach: (TreeDocument) -> Unit) = blocking { signal ->
        // A provider answers with nothing at all when the folder is gone, such as a card that was taken out.
        val cursor = resolver.query(address, if (hasFlags) ColumnsWithFlags else Columns, null, null, null, signal) ?: throw FileNotFoundException()
        cursor.use {
            it.eachDocument(signal::isCanceled, hasFlags, onEach)
            // Half a list would make the missing half look deleted.
            if (it.extras?.getBoolean(DocumentsContract.EXTRA_LOADING) == true) throw IOException()
        }
    }

    override suspend fun read(documentId: String, atMost: Int): ByteArray = blocking { signal ->
        val address = DocumentsContract.buildDocumentUriUsingTree(tree, documentId)
        val file = resolver.openFileDescriptor(address, "r", signal) ?: throw FileNotFoundException()
        // Closing it is the only way to wake up a read that waits for a slow provider.
        signal.setOnCancelListener { runCatching { file.close() } }
        ParcelFileDescriptor.AutoCloseInputStream(file).use { input ->
            val content = ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (content.size() + count > atMost) throw StorageException(StorageProblem.TooLarge)
                content.write(buffer, 0, count)
            }
            content.toByteArray()
        }
    }

    private companion object {
        const val BUFFER = 8 * 1024
    }
}

/** Reads the rows of [Columns], and the flags if they were asked for. Rows without an id or a name, and ones that are not real files, are left out. */
internal fun Cursor.eachDocument(isCancelled: () -> Boolean, hasFlags: Boolean = true, onEach: (TreeDocument) -> Unit) {
    fun number(column: Int) = if (isNull(column)) -1L else getLong(column)
    while (moveToNext()) {
        if (isCancelled()) throw CancellationException("Reading a folder was cancelled")
        if (isNull(0) || isNull(1)) continue
        val flags = if (!hasFlags || isNull(5)) 0 else getInt(5)
        if (flags and Document.FLAG_VIRTUAL_DOCUMENT != 0) continue
        val kind = if (isNull(2)) null else getString(2)
        onEach(TreeDocument(getString(0), getString(1), kind == Document.MIME_TYPE_DIR, number(3), number(4)))
    }
}

/** Runs a blocking call to a provider. Cancelling the coroutine also cancels the call. */
private suspend fun <T> blocking(call: (CancellationSignal) -> T): T = suspendCancellableCoroutine { waiting ->
    val signal = CancellationSignal()
    waiting.invokeOnCancellation { signal.cancel() }
    waiting.resumeWith(
        try {
            Result.success(call(signal))
        } catch (e: IOException) {
            Result.failure(storageFailure(e))
        } catch (e: RuntimeException) {
            // Providers are other apps, and Android passes on whatever they throw.
            Result.failure(storageFailure(e))
        },
    )
}

/** Drops the original error on purpose: its message often holds the address of a folder. */
internal fun storageFailure(e: Exception): Exception = when (e) {
    is CancellationException -> e
    is OperationCanceledException -> CancellationException("Reading a folder was cancelled")
    is StorageException -> e
    is SecurityException -> StorageException(StorageProblem.AccessLost)
    is FileNotFoundException -> StorageException(StorageProblem.Missing)
    else -> StorageException(StorageProblem.Unavailable)
}

/** The address other apps can open, once they are given permission to read it. It is not a file path. */
fun documentUri(treeUri: String, documentId: String): Uri =
    DocumentsContract.buildDocumentUriUsingTree(treeUri.toUri(), documentId)
