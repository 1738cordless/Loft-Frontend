package dev.cordless.loft.core.storage

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Replaces one of Loft's own files in a single step. Until the new content is safely on the device the
 * old file stays as it was, so a full disk or a flat battery can never leave half a file.
 */
@Throws(IOException::class)
fun replaceFile(target: File, write: (OutputStream) -> Unit) {
    val folder = target.absoluteFile.parentFile ?: throw IOException("No folder for the file")
    Files.createDirectories(folder.toPath())
    val fresh = folder.resolve("${target.name}.new")
    try {
        FileOutputStream(fresh).use { out ->
            val buffered = out.buffered()
            write(buffered)
            buffered.flush()
            out.fd.sync()
        }
        Files.move(fresh.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally {
        fresh.delete()
    }
}