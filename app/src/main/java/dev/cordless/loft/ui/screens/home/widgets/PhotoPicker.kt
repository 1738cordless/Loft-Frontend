package dev.cordless.loft.ui.screens.home.widgets

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.unit.coerceAtLeast
import dev.cordless.loft.AppContainer

/**
 * Android's own photo picker, which needs no permission. It answers for the tile that asked. With [films] it offers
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
        val one = rememberLauncherForActivityResult(PickVisualMedia()) { picked(listOfNotNull(it)) }
        val several = rememberLauncherForActivityResult(PickMultipleVisualMedia(most.coerceAtLeast(2))) { picked(it) }
        DisposableEffect(one, several) {
            val request = PickVisualMediaRequest(if (films) PickVisualMedia.ImageAndVideo else PickVisualMedia.ImageOnly)
            start = { if (most > 1) several.launch(request) else one.launch(request) }
            onDispose { start = null }
        }
    }
}
