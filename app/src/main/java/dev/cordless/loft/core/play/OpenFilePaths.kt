package dev.cordless.loft.core.play

import android.content.ContentResolver
import android.provider.DocumentsContract.Document
import android.system.ErrnoException
import android.system.Os
import androidx.core.net.toUri
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.data.emulators.PathResolver
import java.io.IOException

/** [link] is where the system says an open file is. [name] is what the provider calls it. */
data class OpenFile(val link: String, val name: String)

/**
 * The real path of a file, for emulators that take nothing else. Nothing is guessed from the address: Loft opens
 * the file for reading, asks the system where that open file is, and closes it again. An answer that is not
 * clearly on the device's storage or a card counts as no path. The emulator still needs its own access to the file.
 */
class OpenFilePaths(
    private val look: (documentUri: String) -> OpenFile?,
    private val log: (String) -> Unit = { DebugLog.add("Launch", it) },
) : PathResolver {
    override fun pathOf(documentUri: String): String? {
        val file = look(documentUri) ?: return null
        val path = pathOfOpenFile(file.link, file.name)
        log(if (path != null) "the file's place is known" else "the file is not in a place other apps can open")
        return path
    }
}

private const val VOLUME = "[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*"

// The same storage seen from different places in the system. Other apps know it as /storage.
private val internalPlaces = listOf(
    Regex("/storage/emulated/(\\d+)/(.+)"),
    Regex("/data/media/(\\d+)/(.+)"),
    Regex("/mnt/(?:user|pass_through)/\\d+/emulated/(\\d+)/(.+)"),
)
private val cardPlaces = listOf(
    Regex("/storage/($VOLUME)/(.+)"),
    Regex("/mnt/media_rw/($VOLUME)/(.+)"),
    Regex("/mnt/(?:user|pass_through)/\\d+/($VOLUME)/(.+)"),
)

/** Null unless [link] is a plain path on shared storage that ends in [name]. */
internal fun pathOfOpenFile(link: String, name: String): String? {
    if (name.isEmpty() || '/' in name || link.any(Char::isISOControl)) return null
    if (link.substringAfterLast('/') != name) return null
    if (link.drop(1).split('/').any { it.isEmpty() || it == "." || it == ".." }) return null
    internalPlaces.firstNotNullOfOrNull { it.matchEntire(link) }?.destructured?.let { (user, rest) -> return "/storage/emulated/$user/$rest" }
    return cardPlaces.firstNotNullOfOrNull { it.matchEntire(link) }?.destructured?.let { (card, rest) ->
        "/storage/$card/$rest".takeUnless { card == "emulated" || card == "self" }
    }
}

/** Asks this device. Slow, so [GamePlayer] calls it in the background. */
fun openFilePaths(resolver: ContentResolver): PathResolver = OpenFilePaths({ address ->
    try {
        val uri = address.toUri()
        val name = resolver.query(uri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst() && !it.isNull(0)) it.getString(0) else null }
        name?.let { resolver.openFileDescriptor(uri, "r")?.use { file -> OpenFile(Os.readlink("/proc/self/fd/${file.fd}"), it) } }
    } catch (_: IOException) {
        null
    } catch (_: ErrnoException) {
        null
    } catch (_: RuntimeException) {
        // Providers are other apps, and Android passes on whatever they throw.
        null
    }
})
