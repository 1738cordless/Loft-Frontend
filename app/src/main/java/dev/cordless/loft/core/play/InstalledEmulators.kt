package dev.cordless.loft.core.play

import android.content.pm.PackageManager
import dev.cordless.loft.data.emulators.InstalledPackage

fun interface EmulatorFinder {
    /** The ones of [packages] that are on this device and switched on, by package name. */
    fun find(packages: Collection<String>): Map<String, InstalledPackage>
}

/** Asks Android about each package by name. Nothing is cached, so an emulator installed a moment ago is found. */
class PackageEmulatorFinder(private val packages: PackageManager) : EmulatorFinder {
    override fun find(packages: Collection<String>): Map<String, InstalledPackage> =
        packages.mapNotNull(::look).associateBy { it.packageName }

    private fun look(name: String): InstalledPackage? = try {
        val info = packages.getPackageInfo(name, 0)
        if (info.applicationInfo?.enabled == true) InstalledPackage(name, info.versionName, info.longVersionCode) else null
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }
}
