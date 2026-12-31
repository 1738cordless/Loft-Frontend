package dev.cordless.loft.core.storage

import android.content.ContentResolver
import android.content.Intent
import android.database.Cursor
import android.os.OperationCanceledException
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.lang.reflect.Proxy

class StorageTest {
    @get:Rule val temp = TemporaryFolder()

    /** A cursor over plain rows. Android's own in-memory cursor does nothing in unit tests. */
    private fun cursor(vararg rows: List<Any?>): Cursor {
        var at = -1
        return Proxy.newProxyInstance(Cursor::class.java.classLoader, arrayOf(Cursor::class.java)) { _, method, args ->
            when (method.name) {
                "moveToNext" -> ++at < rows.size
                "isNull" -> rows[at][args[0] as Int] == null
                "getString" -> rows[at][args[0] as Int] as String?
                "getLong" -> rows[at][args[0] as Int] as Long
                "getInt" -> rows[at][args[0] as Int] as Int
                else -> null
            }
        } as Cursor
    }

    private val folder = "vnd.android.document/directory"

    @Test fun `rows become documents, and rows nobody could open are left out`() {
        val seen = mutableListOf<TreeDocument>()
        cursor(
            listOf("1", "psx", folder, null, null, 0),
            listOf("2", "Alpha.chd", "application/octet-stream", 42L, 9L, 0),
            listOf("3", null, "text/plain", 1L, 1L, 0),
            listOf(null, "No id", "text/plain", 1L, 1L, 0),
            listOf("5", "Virtual.nes", "x/y", 1L, 1L, 1 shl 9),
            listOf("6", "Unsized.nes", null, null, null, null),
        ).eachDocument(isCancelled = { false }, onEach = seen::add)
        assertEquals(
            listOf(
                TreeDocument("1", "psx", isFolder = true, size = -1, modified = -1),
                TreeDocument("2", "Alpha.chd", isFolder = false, size = 42, modified = 9),
                TreeDocument("6", "Unsized.nes", isFolder = false, size = -1, modified = -1),
            ),
            seen,
        )
    }

    @Test fun `rows without flags are read as they are`() {
        val seen = mutableListOf<TreeDocument>()
        cursor(listOf("2", "Alpha.chd", "application/octet-stream", 42L, 9L)).eachDocument(isCancelled = { false }, hasFlags = false, onEach = seen::add)
        assertEquals(listOf(TreeDocument("2", "Alpha.chd", isFolder = false, size = 42, modified = 9)), seen)
    }

    @Test fun `reading rows stops when cancelled`() {
        var seen = 0
        try {
            cursor(*Array(10) { listOf("$it", "n", folder, null, null, 0) }).eachDocument(isCancelled = { seen == 3 }) { seen++ }
            fail("should have stopped")
        } catch (_: CancellationException) {
            assertEquals(3, seen)
        }
    }

    @Test fun `read access must be among the returned flags`() {
        val read = Intent.FLAG_GRANT_READ_URI_PERMISSION
        val write = Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        assertTrue(allowsReading(read))
        assertTrue(allowsReading(read or write or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION))
        assertFalse(allowsReading(write))
        assertFalse(allowsReading(0))
    }

    @Test fun `every kind of failure gets a plain name and carries no address`() {
        val secret = "content://x/primary:Games"
        assertEquals(StorageProblem.AccessLost, storageFailure(SecurityException(secret)).problemOrNull())
        assertEquals(StorageProblem.Missing, storageFailure(FileNotFoundException(secret)).problemOrNull())
        assertEquals(StorageProblem.Unavailable, storageFailure(IllegalArgumentException(secret)).problemOrNull())
        assertEquals(StorageProblem.Unavailable, storageFailure(IOException(secret)).problemOrNull())
        assertTrue(storageFailure(OperationCanceledException()) is CancellationException)
        assertTrue(storageFailure(CancellationException()) is CancellationException)
        val hidden = storageFailure(SecurityException(secret))
        assertFalse(hidden.stackTraceToString().contains(secret))
    }

    private fun Throwable.problemOrNull() = (this as? StorageException)?.problem

    @Test fun `a file is replaced whole or not at all`() {
        val target = temp.root.resolve("deep/index.json")
        replaceFile(target) { it.write("old".toByteArray()) }
        assertEquals("old", target.readText())
        try {
            replaceFile(target) { it.write("ne".toByteArray()); throw IOException("disk full") }
            fail("should have failed")
        } catch (_: IOException) {
            assertEquals("old", target.readText())
        }
        assertEquals(listOf("index.json"), target.parentFile!!.list()!!.toList())
        replaceFile(target) { it.write("new".toByteArray()) }
        assertEquals("new", target.readText())
    }

    /** The promise to never write, checked against the code itself. */
    @Test fun `the storage code has no way to write to the player's folders`() {
        val forbidden = listOf(
            "FLAG_GRANT_WRITE", "openOutputStream", "createDocument", "deleteDocument", "renameDocument", "moveDocument", "copyDocument",
            "removeDocument", "resolver.insert(", "resolver.delete(", "resolver.update(", "MANAGE_EXTERNAL_STORAGE", "getExternalStorageDirectory", "\"rw", "\"w\"", "\"wt\"",
        )
        val source = listOf("core/storage", "data/library").flatMap { File("src/main/java/dev/cordless/loft/$it").listFiles()!!.toList() }
        assertTrue(source.isNotEmpty())
        source.forEach { file -> forbidden.forEach { assertFalse("${file.name} uses $it", it in file.readText()) } }
        assertEquals("content", ContentResolver.SCHEME_CONTENT)
    }
}
