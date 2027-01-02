package dev.cordless.loft.ui.screens.systems

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.data.scrape.Answer
import dev.cordless.loft.data.scrape.MediaOption
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal sealed interface GalleryPreview {
    data object Loading : GalleryPreview
    data object Unavailable : GalleryPreview
    class Original(val bytes: ByteArray) : GalleryPreview
}

/** Only a cell outside focus has no preview. A pending or failed original never uses a grid file. */
internal fun galleryModel(preview: GalleryPreview?, thumbnail: File?): Any? =
    if (preview == null) thumbnail else (preview as? GalleryPreview.Original)?.bytes

/** One gallery, not one request per renderer. All calls run on the session's main scope. */
internal class GalleryPreviews(
    private val scope: CoroutineScope,
    private val original: suspend (MediaOption) -> Answer<ByteArray>,
) {
    private var option: MediaOption? = null
    private var transfer: Deferred<ByteArray?>? = null
    private var thumbnails: Job? = null
    private var shown by mutableStateOf<Pair<MediaOption, GalleryPreview>?>(null)

    fun preview(forOption: MediaOption): GalleryPreview =
        shown?.takeIf { it.first == forOption }?.second ?: GalleryPreview.Loading

    fun image(forOption: MediaOption): ByteArray? = (preview(forOption) as? GalleryPreview.Original)?.bytes

    fun focus(next: MediaOption, fill: suspend (ByteArray?) -> Unit) {
        // Cancelling a save resumes grid work without losing the current decode or transfer.
        val existing = transfer
        if (option == next && existing != null && !existing.isCancelled && preview(next) != GalleryPreview.Unavailable) {
            thumbnails?.cancel()
            thumbnails = scope.launch { fill(existing.await()) }
            return
        }
        cancel()
        option = next
        // The provider serializes traffic. Do not queue even the first thumbnail ahead of focus.
        val request = scope.async {
            val bytes = (original(next) as? Answer.Found)?.value
            ensureActive()
            shown = next to if (bytes == null) GalleryPreview.Unavailable else GalleryPreview.Original(bytes)
            bytes
        }
        transfer = request
        thumbnails = scope.launch { fill(request.await()) }
    }

    /** A tap may pick a different tile. Null tells the store to download that tile's own original. */
    suspend fun forSave(picked: MediaOption): ByteArray? {
        thumbnails?.cancel()
        thumbnails = null
        return if (option == picked) transfer?.await() else null
    }

    fun cancel(keepImage: Boolean = false) {
        thumbnails?.cancel()
        transfer?.cancel()
        thumbnails = null
        transfer = null
        option = null
        // The outgoing sheet can still be drawn briefly after the page was dismissed.
        if (!keepImage) shown = null
    }
}