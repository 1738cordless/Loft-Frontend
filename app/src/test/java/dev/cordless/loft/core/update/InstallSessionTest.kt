package dev.cordless.loft.core.update

import android.app.PendingIntent
import android.content.pm.PackageInstaller
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Test

class InstallSessionTest {
    @Test fun `every PackageInstaller status maps to a clear install outcome`() {
        assertEquals(InstallOutcome.PendingUserAction, installOutcomeFor(PackageInstaller.STATUS_PENDING_USER_ACTION))
        assertEquals(InstallOutcome.Succeeded, installOutcomeFor(PackageInstaller.STATUS_SUCCESS))
        assertEquals(InstallOutcome.Cancelled, installOutcomeFor(PackageInstaller.STATUS_FAILURE_ABORTED))
        assertEquals(InstallOutcome.Failed(UpdateProblem.NoSpace), installOutcomeFor(PackageInstaller.STATUS_FAILURE_STORAGE))
        assertEquals(InstallOutcome.Failed(UpdateProblem.InstallConflict), installOutcomeFor(PackageInstaller.STATUS_FAILURE_CONFLICT))
        assertEquals(
            InstallOutcome.Failed(UpdateProblem.InstallIncompatible),
            installOutcomeFor(PackageInstaller.STATUS_FAILURE_INCOMPATIBLE),
        )
        assertEquals(InstallOutcome.Failed(UpdateProblem.Unreadable), installOutcomeFor(PackageInstaller.STATUS_FAILURE_INVALID))
        assertEquals(InstallOutcome.Failed(UpdateProblem.InstallBlocked), installOutcomeFor(PackageInstaller.STATUS_FAILURE_BLOCKED))
        assertEquals(InstallOutcome.Failed(UpdateProblem.InstallFailed), installOutcomeFor(PackageInstaller.STATUS_FAILURE))
        assertEquals(InstallOutcome.Failed(UpdateProblem.InstallFailed), installOutcomeFor(999))
    }

    @Test fun `pending intent flags include FLAG_MUTABLE on Android 12+ and stay compatible on Android 11`() {
        assertEquals(
            PendingIntent.FLAG_UPDATE_CURRENT,
            installResultPendingIntentFlags(Build.VERSION_CODES.R),
        )
        assertEquals(
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            installResultPendingIntentFlags(Build.VERSION_CODES.S),
        )
        assertEquals(
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            installResultPendingIntentFlags(36),
        )
    }
}
