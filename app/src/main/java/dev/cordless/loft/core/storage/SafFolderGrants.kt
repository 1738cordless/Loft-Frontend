package dev.cordless.loft.core.storage

import android.content.ContentResolver
import android.content.Intent
import android.provider.DocumentsContract
import androidx.core.net.toUri

class SafFolderGrants(private val resolver: ContentResolver) : FolderGrants {
    override fun take(treeUri: String, returnedFlags: Int): GrantResult {
        val uri = treeUri.toUri()
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || !DocumentsContract.isTreeUri(uri)) return GrantResult.NotAFolder
        if (!allowsReading(returnedFlags)) return GrantResult.NoReadAccess
        // The picker may offer more than reading. Only reading is kept.
        return try {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (isHeld(treeUri)) GrantResult.Kept else GrantResult.NotKept
        } catch (_: SecurityException) {
            GrantResult.NotKept
        }
    }

    override fun isHeld(treeUri: String): Boolean {
        val uri = treeUri.toUri()
        return resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
    }

    override fun release(treeUri: String) {
        try {
            resolver.releasePersistableUriPermission(treeUri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            // It was already gone.
        }
    }
}

internal fun allowsReading(returnedFlags: Int) = returnedFlags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0
