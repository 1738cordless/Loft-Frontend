package dev.cordless.loft.core.launch

import android.app.Activity
import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.Intent
import dev.cordless.loft.AppContainer
import dev.cordless.loft.core.device.DebugLog

enum class LaunchOutcome { Started, Missing, Refused }

/** Opens other apps on the screen the player chose. */
class AppLauncher(private val app: AppContainer) {
    fun launch(ref: AppRef, screen: LaunchScreen): LaunchOutcome {
        val roles = app.roles
        val displayId = if (screen == LaunchScreen.Bottom) roles.handsId ?: roles.stageId else roles.stageId
        // Android stops Loft's main activity when the app covers it. That must not close the other
        // screen, but the flag would wrongly outlive a launch that leaves the main activity alone.
        app.keepSecondScreen = displayId == app.mainDisplayId
        val outcome = try {
            start(ref, displayId)
            LaunchOutcome.Started
        } catch (_: ActivityNotFoundException) {
            LaunchOutcome.Missing
        } catch (e: SecurityException) {
            DebugLog.add("Launch", "display $displayId refused ${ref.packageName}: ${e.message}")
            startAnywhere(ref)
        }
        if (outcome != LaunchOutcome.Started) app.keepSecondScreen = false
        DebugLog.add("Launch", "${ref.packageName} on display $displayId: $outcome")
        return outcome
    }

    /** Some firmware will not open other apps on its second display. Opening it somewhere beats an error. */
    private fun startAnywhere(ref: AppRef): LaunchOutcome = try {
        app.keepSecondScreen = true
        start(ref, displayId = null)
        LaunchOutcome.Started
    } catch (_: ActivityNotFoundException) {
        LaunchOutcome.Missing
    } catch (e: SecurityException) {
        DebugLog.add("Launch", "Android refused ${ref.packageName}: ${e.message}")
        LaunchOutcome.Refused
    }

    private fun start(ref: AppRef, displayId: Int?) {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ref.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        val options = ActivityOptions.makeBasic()
        displayId?.let(options::setLaunchDisplayId)
        val from: Activity? = app.host
        (from ?: app.context).startActivity(intent, options.toBundle())
    }
}
