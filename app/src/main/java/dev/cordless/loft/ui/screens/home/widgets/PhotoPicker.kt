package dev.cordless.loft.ui.screens.home.widgets

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import dev.cordless.loft.AppContainer

/** Android's own photo picker, which needs no permission. It answers for the tile that asked. */
class PhotoPicker(private val app: AppContainer, private val onPicked: (tileId: String, uri: Uri) -> Unit) {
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
        val launcher = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
            app.keepSecondScreen = false
            val tileId = askedBy
            askedBy = null
            if (uri != null && tileId != null) onPicked(tileId, uri)
        }
        DisposableEffect(launcher) {
            start = { launcher.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
            onDispose { start = null }
        }
    }
}
