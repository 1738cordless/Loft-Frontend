package dev.cordless.loft.core.launch

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import kotlinx.coroutines.launch

/** A saved pin is not authority to uninstall anything. Require the exact current launcher entry. */
internal fun uninstallPackage(ref: AppRef, installed: List<InstalledApp>?, own: String): String? =
    installed?.firstOrNull { it.ref.isSameApp(ref) }?.ref?.packageName?.takeUnless { it == own }

/** Only request Android's confirmation. InstalledApps watches package changes, including removal. */
internal fun requestAppUninstall(app: AppContainer, ref: AppRef): PadResult {
    app.main.launch {
        app.focus.buttonsReleased()
        val target = uninstallPackage(ref, app.installedApps.all, app.context.packageName)
        val error = if (target == null) {
            app.installedApps.refresh()
            R.string.android_missing
        } else {
            // Keep the user-facing system prompt rather than initiating a PackageInstaller session.
            @Suppress("DEPRECATION")
            val prompt = Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.fromParts("package", target, null))
            if (AppLauncher(app).launchIntent(prompt, null, "Uninstall") == LaunchOutcome.Started) return@launch
            R.string.android_uninstall_refused
        }
        Toast.makeText(app.context, error, Toast.LENGTH_SHORT).show()
        app.session.finish(PadResult.Failed)
    }
    return PadResult.Opened
}