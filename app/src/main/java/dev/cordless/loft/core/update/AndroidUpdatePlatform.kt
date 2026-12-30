package dev.cordless.loft.core.update

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.system.ErrnoException
import android.system.OsConstants
import androidx.core.net.toUri
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.loft
import java.io.File
import java.io.IOException

private const val APK_TYPE = "application/vnd.android.package-archive"
private const val SESSION_ENTRY = "base.apk"
private const val COPY_BUFFER = 64 * 1024
private val PUBLIC_FOLDER = "${Environment.DIRECTORY_DOWNLOADS}/Loft/"

internal fun installResultPendingIntentFlags(sdkInt: Int): Int =
    if (sdkInt >= Build.VERSION_CODES.S) {
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
    } else {
        PendingIntent.FLAG_UPDATE_CURRENT
    }

internal fun installResultIntent(context: Context): Intent =
    Intent(context, UpdateInstallReceiver::class.java).apply {
        action = UpdateInstallReceiver.ACTION_INSTALL_RESULT
    }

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

    override fun startInstallSession(apk: File): InstallStart {
        val installer = packages.packageInstaller
        abandonStaleSessions(installer)
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            setInstallReason(PackageManager.INSTALL_REASON_USER)
        }
        var sessionId = PackageInstaller.SessionInfo.INVALID_ID
        return try {
            sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                session.openWrite(SESSION_ENTRY, 0L, apk.length()).use { out ->
                    apk.inputStream().use { input -> input.copyTo(out, COPY_BUFFER) }
                    session.fsync(out)
                }
                session.commit(installResultSender(sessionId))
            }
            DebugLog.add("Update", "committed install session $sessionId for ${apk.name}")
            InstallStart.Started(sessionId)
        } catch (e: IOException) {
            abandonQuietly(installer, sessionId)
            DebugLog.add("Update", "failed staging install session: ${e.message}")
            InstallStart.Failed(if (isOutOfSpace(e)) UpdateProblem.NoSpace else UpdateProblem.InstallFailed)
        } catch (e: SecurityException) {
            abandonQuietly(installer, sessionId)
            DebugLog.add("Update", "install session refused: ${e.message}")
            InstallStart.Failed(UpdateProblem.InstallBlocked)
        } catch (e: RuntimeException) {
            abandonQuietly(installer, sessionId)
            DebugLog.add("Update", "install session error: ${e.message}")
            InstallStart.Failed(UpdateProblem.InstallFailed)
        }
    }

    override fun hasActiveInstallSession(sessionId: Int): Boolean {
        if (sessionId == PackageInstaller.SessionInfo.INVALID_ID) return false
        return runCatching { packages.packageInstaller.getSessionInfo(sessionId) != null }.getOrDefault(false)
    }

    private fun installResultSender(sessionId: Int): IntentSender = PendingIntent.getBroadcast(
        context,
        sessionId,
        installResultIntent(context),
        installResultPendingIntentFlags(Build.VERSION.SDK_INT),
    ).intentSender

    private fun abandonStaleSessions(installer: PackageInstaller) {
        val sessions = runCatching { installer.mySessions }.getOrDefault(emptyList())
        for (info in sessions) {
            abandonQuietly(installer, info.sessionId)
        }
    }

    private fun abandonQuietly(installer: PackageInstaller, sessionId: Int) {
        if (sessionId == PackageInstaller.SessionInfo.INVALID_ID) return
        runCatching { installer.abandonSession(sessionId) }
    }

    private fun isOutOfSpace(error: IOException): Boolean {
        var current: Throwable? = error
        while (current != null) {
            if (current is ErrnoException && current.errno == OsConstants.ENOSPC) return true
            val message = current.message.orEmpty()
            if (message.contains("ENOSPC", ignoreCase = true) || message.contains("No space", ignoreCase = true)) {
                return true
            }
            current = current.cause
        }
        return false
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
