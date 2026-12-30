package dev.cordless.loft.core.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.loft

/** Maps an Android [PackageInstaller] status code to an [InstallOutcome]. */
fun installOutcomeFor(status: Int): InstallOutcome = when (status) {
    PackageInstaller.STATUS_PENDING_USER_ACTION -> InstallOutcome.PendingUserAction
    PackageInstaller.STATUS_SUCCESS -> InstallOutcome.Succeeded
    PackageInstaller.STATUS_FAILURE_ABORTED -> InstallOutcome.Cancelled
    PackageInstaller.STATUS_FAILURE_STORAGE -> InstallOutcome.Failed(UpdateProblem.NoSpace)
    PackageInstaller.STATUS_FAILURE_CONFLICT -> InstallOutcome.Failed(UpdateProblem.InstallConflict)
    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> InstallOutcome.Failed(UpdateProblem.InstallIncompatible)
    PackageInstaller.STATUS_FAILURE_INVALID -> InstallOutcome.Failed(UpdateProblem.Unreadable)
    PackageInstaller.STATUS_FAILURE_BLOCKED -> InstallOutcome.Failed(UpdateProblem.InstallBlocked)
    else -> InstallOutcome.Failed(UpdateProblem.InstallFailed)
}

/**
 * Receives status callbacks from Android's system [PackageInstaller] for Loft's update sessions.
 * Declared non-exported in AndroidManifest.xml and targeted only by an explicit component Intent.
 */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_RESULT) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, PackageInstaller.SessionInfo.INVALID_ID)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        DebugLog.add("Update", "installer status=$status session=$sessionId${message?.let { " ($it)" }.orEmpty()}")

        val updater = context.loft.updater
        when (val outcome = installOutcomeFor(status)) {
            InstallOutcome.PendingUserAction -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (confirm == null || !openSystemConfirmation(context, confirm)) {
                    abandonQuietly(context, sessionId)
                    updater.onInstallResult(sessionId, InstallOutcome.Failed(UpdateProblem.InstallerMissing))
                } else {
                    updater.onInstallResult(sessionId, InstallOutcome.PendingUserAction)
                }
            }
            InstallOutcome.Succeeded -> {
                updater.onInstallResult(sessionId, InstallOutcome.Succeeded)
                reopenLoftIfClosed(context)
            }
            InstallOutcome.Cancelled, is InstallOutcome.Failed -> {
                updater.onInstallResult(sessionId, outcome)
            }
        }
    }

    private fun openSystemConfirmation(context: Context, confirm: Intent): Boolean {
        val app = context.loft
        app.keepSecondScreen = true
        val host = app.host?.takeIf { !it.isFinishing && !it.isDestroyed }
        val launchIntent = Intent(confirm)
        if (host == null) launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            (host ?: context).startActivity(launchIntent)
            true
        } catch (e: Exception) {
            app.keepSecondScreen = false
            DebugLog.add("Update", "could not open installer confirmation: ${e.message}")
            false
        }
    }

    private fun abandonQuietly(context: Context, sessionId: Int) {
        if (sessionId == PackageInstaller.SessionInfo.INVALID_ID) return
        runCatching { context.packageManager.packageInstaller.abandonSession(sessionId) }
    }

    private fun reopenLoftIfClosed(context: Context) {
        val app = context.loft
        if (app.host?.let { !it.isFinishing && !it.isDestroyed } == true) return
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        try {
            context.startActivity(launch)
        } catch (e: Exception) {
            DebugLog.add("Update", "could not reopen Loft after update: ${e.message}")
        }
    }

    companion object {
        const val ACTION_INSTALL_RESULT = "dev.cordless.loft.action.INSTALL_UPDATE_RESULT"
    }
}
