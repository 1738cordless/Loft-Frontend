package dev.cordless.loft.core.update

import java.io.File
import java.security.MessageDigest

fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().toHex()
}

/** Is this the file that was published, byte for byte? */
fun checkFile(file: File, build: UpdateBuild): UpdateProblem? = when {
    file.length() != build.size -> UpdateProblem.WrongSize
    sha256(file) != build.sha256 -> UpdateProblem.WrongHash
    else -> null
}

/**
 * Will Android install [update] over [installed]? "App not installed as package conflicts with an
 * existing package" means one of these is false, so all of them are proven before Android is asked.
 */
fun checkIdentity(update: ApkIdentity?, installed: ApkIdentity, androidLevel: Int): UpdateProblem? = when {
    update == null -> UpdateProblem.Unreadable
    update.packageName != installed.packageName -> UpdateProblem.WrongApp
    update.versionCode <= installed.versionCode -> UpdateProblem.NotNewer
    update.minSdk > androidLevel -> UpdateProblem.NeedsNewerAndroid
    update.signers.isEmpty() || update.signers != installed.signers -> UpdateProblem.DifferentKey
    else -> null
}
