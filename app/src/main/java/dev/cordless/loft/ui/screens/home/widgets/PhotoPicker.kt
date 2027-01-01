package dev.cordless.loft.ui.screens.home.widgets

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import dev.cordless.loft.AppContainer
import dev.cordless.loft.core.storage.OpenFiles

/**
 * Android's own file manager, which needs no permission. It answers for the tile that asked. With [films] it offers
 * videos too, and with [most] above one several things can be picked, which arrive one after the other.
 */
class PhotoPicker(
    private val app: AppContainer, private val films: Boolean = false, private val most: Int = 1, private val onPicked: (tileId: String, uri: Uri) -> Unit,
) {
    /** Only there while the hands are on screen, because Android ties the picker to a window. */
    private var start: (() -> Unit)? = null
    private var askedBy: String? = null

    /** False when this device has nothing to pick pictures with. */
    fun open(tileId: String): Boolean {
        val start = start ?: return false
        askedBy = tileId
        // The picker may cover Loft's main activity, which must not close the other screen.
        app.keepSecondScreen = true
        return try {
            start()
            true
        } catch (_: ActivityNotFoundException) {
            app.keepSecondScreen = false
            false
        }
    }

    @Composable
    fun Register() {
        fun picked(uris: List<Uri>) {
            app.keepSecondScreen = false
            val tileId = askedBy
            askedBy = null
            if (tileId != null) uris.take(most).forEach { onPicked(tileId, it) }
        }
        val files = rememberLauncherForActivityResult(OpenFiles(several = most > 1)) { picked(it) }
        DisposableEffect(files) {
            val own = { files.launch(if (films) arrayOf("image/*", "video/*") else arrayOf("image/*")) }
            start = own
            // After a swap the other window is there already, and its way in must stay.
            onDispose { if (start === own) start = null }
        }
    }
}
