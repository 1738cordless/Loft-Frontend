package dev.cordless.loft.core.launch

import android.content.ComponentName
import kotlinx.serialization.Serializable

/** An installed app, as saved in a layout. The label is kept so the tile has a name before Android answers. */
@Serializable
data class AppRef(val packageName: String, val activity: String, val label: String) {
    val component get() = ComponentName(packageName, activity)

    /** Two refs are the same app even if its name has changed since. */
    fun isSameApp(other: AppRef) = packageName == other.packageName && activity == other.activity
}

/** Which screen an app opens on. Only a choice on dual-screen devices. */
@Serializable
enum class LaunchScreen { Top, Bottom }
