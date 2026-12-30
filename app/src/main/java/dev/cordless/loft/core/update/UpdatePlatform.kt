package dev.cordless.loft.core.update

import java.io.File

/** The few things only Android can do. All may take a while, except the `open` calls and [onReturned], which need the main thread. */
interface UpdatePlatform {
    /** Our own package, version and signature, as Android has them installed. */
    fun installed(): ApkIdentity

    /** What Android reads from an APK file, or null when it cannot. */
    fun inspect(apk: File): ApkIdentity?
    fun freeSpace(dir: File): Long
    fun mayInstall(): Boolean

    /** Replaces any earlier copy in Download/Loft. */
    fun copyToDownloads(apk: File): Boolean

    fun openInstallPermission(): Boolean

    /** Streams [apk] into an Android PackageInstaller session and commits it. Runs on IO. */
    fun startInstallSession(apk: File): InstallStart

    /** True while Android still tracks [sessionId] as an active or pending install session. */
    fun hasActiveInstallSession(sessionId: Int): Boolean

    fun openDownloads(): Boolean

    /** The player is back in Loft after one of the `open` calls. */
    fun onReturned()
}
