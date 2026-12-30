package dev.cordless.loft.core.update

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.loft
import java.io.File
import java.io.IOException

private const val APK_TYPE = "application/vnd.android.package-archive"
private val PUBLIC_FOLDER = "${Environment.DIRECTORY_DOWNLOADS}/Loft/"

class AndroidUpdatePlatform(private val context: Context) : UpdatePlatform {
    private val packages get() = context.packageManager

    override fun installed(): ApkIdentity =
        packages.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).identity()

    // Android 11 only collects an archive's certificates when the older flag is there too.
    @Suppress("DEPRECATION")
    @SuppressLint("PackageManagerGetSignatures")
    override fun inspect(apk: File): ApkIdentity? = packages.getPackageArchiveInfo(
        apk.path, PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES,
    )?.identity()

    private fun PackageInfo.identity() = ApkIdentity(
        packageName = packageName,
        versionCode = longVersionCode,
        minSdk = applicationInfo?.minSdkVersion ?: 0,
        signers = (signingInfo?.apkContentsSigners ?: olderSignatures()).map { sha256(it.toByteArray()) }.toSet(),
    )

    @Suppress("DEPRECATION")
    private fun PackageInfo.olderSignatures() = signatures.orEmpty()

    override fun freeSpace(dir: File): Long {
        dir.mkdirs()
        return dir.usableSpace
    }

    override fun mayInstall(): Boolean = packages.canRequestPackageInstalls()

    override fun copyToDownloads(apk: File): Boolean = try {
        deleteOldCopies()
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, apk.name)
            put(MediaStore.MediaColumns.MIME_TYPE, APK_TYPE)
            put(MediaStore.MediaColumns.RELATIVE_PATH, PUBLIC_FOLDER)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val target = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("No place for the copy")
        try {
            val out = resolver.openOutputStream(target) ?: throw IOException("Could not open the copy")
            out.use { apk.inputStream().use { input -> input.copyTo(it) } }
            resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(target, null, null)
            throw e
        }
        true
    } catch (e: Exception) {
        // Storage services differ per device and fail in many ways. None of them may take Loft down.
        DebugLog.add("Update", "no copy in $PUBLIC_FOLDER: ${e.message}")
        false
    }

    /** Android only shows us, and only lets us delete, copies this app made. */
    private fun deleteOldCopies() {
        val downloads = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        context.contentResolver.query(
            downloads, arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.OWNER_PACKAGE_NAME} = ?",
            arrayOf(PUBLIC_FOLDER, context.packageName), null,
        )?.use { rows ->
            while (rows.moveToNext()) {
                context.contentResolver.delete(ContentUris.withAppendedId(downloads, rows.getLong(0)), null, null)
            }
        }
    }

    override fun openInstallPermission(): Boolean = open(
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()),
    )

    override fun openInstaller(apk: File): Boolean {
        val address = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        return open(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(address, APK_TYPE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                // Loft's own task closes the moment it is replaced. In a task of its own, Android's
                // screen stays to say it is done, with its Open button.
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    override fun openDownloads(): Boolean =
        open(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    /** Starts from the activity in front, so it opens on the screen the player is using. */
    private fun open(intent: Intent): Boolean {
        val app = context.loft
        app.keepSecondScreen = true
        val host = app.host
        if (host == null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            (host ?: context).startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            refused(e)
        } catch (e: SecurityException) {
            refused(e)
        }
    }

    private fun refused(e: Exception): Boolean {
        context.loft.keepSecondScreen = false
        DebugLog.add("Update", "could not open it: ${e.message}")
        return false
    }

    override fun onReturned() {
        // If the other app never covered the main screen, the flag is still up and would outlive its reason.
        context.loft.keepSecondScreen = false
    }
}
