package dev.cordless.loft.core.play

import android.content.ContentResolver
import androidx.core.net.toUri
import dev.cordless.loft.core.storage.documentUri
import dev.cordless.loft.data.emulators.GameToLaunch
import dev.cordless.loft.data.emulators.LaunchProblem
import dev.cordless.loft.data.library.LaunchReference
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

fun interface GameFiles {
    /** Null when Loft can open the file right now. */
    suspend fun problemWith(uri: String): LaunchProblem?
}

/** Opens the file and closes it again. An emulator could only say that it failed, not why. */
class ContentGameFiles(private val resolver: ContentResolver) : GameFiles {
    override suspend fun problemWith(uri: String): LaunchProblem? = runInterruptible(Dispatchers.IO) {
        try {
            resolver.openFileDescriptor(uri.toUri(), "r").use { if (it == null) LaunchProblem.FileMissing else null }
        } catch (e: IOException) {
            accessProblem(e)
        } catch (e: RuntimeException) {
            // Providers are other apps, and Android passes on whatever they throw.
            accessProblem(e)
        }
    }
}

/** The error itself is dropped on purpose: its message often holds the address of the file. */
internal fun accessProblem(e: Exception): LaunchProblem = when (e) {
    is SecurityException -> LaunchProblem.NoAccess
    is FileNotFoundException, is IllegalArgumentException -> LaunchProblem.FileMissing
    else -> LaunchProblem.NoAccess
}

/** Turns what the library knows about a game into what a launch needs. */
fun LaunchReference.toGame(gameId: String, systemId: String) = GameToLaunch(
    gameId = gameId,
    systemId = systemId,
    fileName = fileName,
    uri = documentUri(treeUri, documentId).toString(),
    partUris = partIds.map { documentUri(treeUri, it).toString() },
    isComplete = isComplete,
)
