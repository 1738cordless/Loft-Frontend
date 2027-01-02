package dev.cordless.loft.core.launch

import android.app.Activity
import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.SystemClock
import dev.cordless.loft.AppContainer
import dev.cordless.loft.core.device.DebugLog

enum class LaunchOutcome { Started, Missing, Refused }

/** Opens other apps and games on the screen the player chose. */
class AppLauncher(private val app: AppContainer) {
    private fun appIntent(ref: AppRef) = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ref.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

    fun launch(ref: AppRef, screen: LaunchScreen?): LaunchOutcome =
        launchIntent(appIntent(ref), screen, ref.packageName).also { app.quickApps.record(ref, it) }

    /** The tray must never retry on an arbitrary screen: another app could be using it. */
    internal fun launchHere(ref: AppRef, displayId: Int): LaunchOutcome =
        launchOn(appIntent(ref), displayId, ref.packageName, allowFallback = false)
            .also { app.quickApps.record(ref, it) }

    fun launchIntent(intent: Intent, screen: LaunchScreen?, label: String = intent.component?.packageName ?: "intent"): LaunchOutcome {
        val displayId = resolveLaunchDisplayId(app.roles, screen, app.settings.value.screensSwapped)
        return launchOn(intent, displayId, label, allowFallback = true)
    }

    private fun launchOn(intent: Intent, displayId: Int?, label: String, allowFallback: Boolean): LaunchOutcome {
        // Android stops Loft's main activity when the app covers it. That must not close the other
        // screen, but the flag would wrongly outlive a launch that leaves the main activity alone.
        app.lastAppLaunchAt = SystemClock.uptimeMillis()
        app.keepSecondScreen = shouldKeepSecondScreen(displayId, app.mainDisplayId)
        val outcome = try {
            start(intent, displayId)
            LaunchOutcome.Started
        } catch (_: ActivityNotFoundException) {
            LaunchOutcome.Missing
        } catch (e: SecurityException) {
            DebugLog.add("Launch", "display $displayId refused $label: ${e.message}")
            if (allowFallback) startAnywhere(intent, label) else LaunchOutcome.Refused
        } catch (e: IllegalArgumentException) {
            DebugLog.add("Launch", "display $displayId unavailable for $label: ${e.message}")
            if (allowFallback) startAnywhere(intent, label) else LaunchOutcome.Refused
        }
        if (outcome != LaunchOutcome.Started) app.keepSecondScreen = false
        DebugLog.add("Launch", "$label on display ${displayId ?: "default"}: $outcome")
        return outcome
    }

    /** Some firmware will not open other apps on its second display. Opening it somewhere beats an error. */
    private fun startAnywhere(intent: Intent, label: String): LaunchOutcome = try {
        app.keepSecondScreen = true
        start(intent, displayId = null)
        LaunchOutcome.Started
    } catch (_: ActivityNotFoundException) {
        LaunchOutcome.Missing
    } catch (e: SecurityException) {
        DebugLog.add("Launch", "Android refused $label: ${e.message}")
        LaunchOutcome.Refused
    }

    private fun start(intent: Intent, displayId: Int?) {
        val prepared = Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val options = ActivityOptions.makeBasic()
        displayId?.let(options::setLaunchDisplayId)
        val from: Activity? = app.host
        (from ?: app.context).startActivity(prepared, options.toBundle())
    }
}
