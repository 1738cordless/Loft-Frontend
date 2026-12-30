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
    fun openInstaller(apk: File): Boolean
    fun openDownloads(): Boolean

    /** The player is back in Loft after one of the `open` calls. */
    fun onReturned()
}
