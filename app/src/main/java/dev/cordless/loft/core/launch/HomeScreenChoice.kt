package dev.cordless.loft.core.launch

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import dev.cordless.loft.core.device.DebugLog

/**
 * Whether Android may offer Loft for the Home button. It is off until the player asks for it in Settings, and even
 * then it is Android's own page where they choose, and where they can choose another one again.
 */
class HomeScreenChoice(private val context: Context) {
    private val alias = ComponentName(context.packageName, "dev.cordless.loft.HomeAlias")

    val isOffered: Boolean
        get() = context.packageManager.getComponentEnabledSetting(alias) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    /** False when this device has no page to choose on. Nothing is left switched on then. */
    fun offer(on: Boolean): Boolean {
        switch(on)
        if (!on) return true
        return try {
            context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            switch(false)
            DebugLog.add("Home", "no page to choose a home screen on")
            false
        }
    }

    private fun switch(on: Boolean) = context.packageManager.setComponentEnabledSetting(
        alias, if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP,
    )
}
