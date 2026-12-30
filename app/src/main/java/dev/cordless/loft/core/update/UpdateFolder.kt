package dev.cordless.loft.core.update

import java.io.File

/** Loft's private folder for downloaded updates. It never holds more than one version. */
class UpdateFolder(val dir: File) {
    fun apk(build: UpdateBuild) = dir.resolve(build.file)
    fun part(build: UpdateBuild) = dir.resolve(build.file + ".part")

    /** Removes everything that does not belong to [build]. */
    fun keepOnly(build: UpdateBuild?) {
        val keep = build?.let { setOf(apk(it), part(it)) }.orEmpty()
        dir.listFiles()?.filter { it !in keep }?.forEach { it.delete() }
    }

    /** Turns a finished part into the APK. */
    fun complete(build: UpdateBuild) {
        apk(build).delete()
        if (!part(build).renameTo(apk(build))) throw UpdateException(UpdateProblem.NoSpace)
    }

    fun delete(build: UpdateBuild) {
        apk(build).delete()
        part(build).delete()
    }

    fun bytesOf(build: UpdateBuild): Long = maxOf(part(build).length(), apk(build).length())
}
