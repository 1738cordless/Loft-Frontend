package dev.cordless.loft.core.launch

import android.content.ContentResolver
import androidx.core.net.toUri
import dev.cordless.loft.data.emulators.upTo
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/** The app a file in an Android folder names. Without an [activity] it is whatever the app opens with. */
data class NamedApp(val packageName: String, val activity: String? = null)

private const val AT_MOST = 1024
private val packageShape = Regex("""[A-Za-z]\w*(\.[A-Za-z_]\w*)+""")
private val classShape = Regex("""\.?[A-Za-z_][\w$]*(\.[A-Za-z_][\w$]*)*""")

/**
 * Reads "package/activity" or just "package" from the first line. Anything else is refused as a whole, so nothing
 * but the name of an app ever leaves the file.
 */
internal fun namedAppIn(text: String): NamedApp? {
    val line = text.removePrefix("\uFEFF").lineSequence().first().trim()
    val packageName = line.substringBefore('/')
    if (!packageShape.matches(packageName)) return null
    if ('/' !in line) return NamedApp(packageName)
    val activity = line.substringAfter('/')
    if (!classShape.matches(activity)) return null
    val full = when {
        activity.startsWith('.') -> packageName + activity
        '.' !in activity -> "$packageName.$activity"
        else -> activity
    }
    return NamedApp(packageName, full)
}

/**
 * The entry on this device that the file means. Apps rename their activities in updates, so when that one is gone
 * the app itself still counts. Only what a launcher may open is ever returned.
 */
internal fun NamedApp.refIn(apps: List<InstalledApp>): AppRef? {
    val doors = apps.filter { it.ref.packageName == packageName }
    return (doors.firstOrNull { it.ref.activity == activity } ?: doors.firstOrNull())?.ref
}

/** Null when the file can't be read or does not name an app. Nothing about it is logged. */
internal suspend fun readNamedApp(resolver: ContentResolver, uri: String): NamedApp? = runInterruptible(Dispatchers.IO) {
    try {
        resolver.openInputStream(uri.toUri())?.use { namedAppIn(it.upTo(AT_MOST).decodeToString()) }
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        // Providers are other apps, and Android passes on whatever they throw.
        null
    }
}
