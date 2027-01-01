package dev.cordless.loft.ui.screens.systems

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.data.scrape.Answer
import dev.cordless.loft.data.scrape.MediaOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** One gallery, not one request per renderer. All calls run on the session's main scope. */
internal class GalleryPreviews(
    private val scope: CoroutineScope,
    private val original: suspend (MediaOption) -> Answer<ByteArray>,
) {
    private var option: MediaOption? = null
    private var transfer: Deferred<ByteArray?>? = null
    private var thumbnails: Job? = null
    private var shown by mutableStateOf<Pair<MediaOption, ByteArray>?>(null)

    fun image(forOption: MediaOption): ByteArray? = shown?.takeIf { it.first == forOption }?.second

    fun focus(next: MediaOption, fill: suspend (ByteArray?) -> Unit) {
        cancel()
        option = next
        // The provider serializes traffic. Do not queue even the first thumbnail ahead of focus.
        val request = scope.async {
            val bytes = (original(next) as? Answer.Found)?.value
            ensureActive()
            if (bytes != null) shown = next to bytes
            bytes
        }
        transfer = request
        thumbnails = scope.launch { fill(request.await()) }
    }

    /** A tap may pick a different tile. Null tells the store to download that tile's own original. */
    suspend fun forSave(picked: MediaOption): ByteArray? {
        thumbnails?.cancel()
        val request = transfer
        return try {
            if (option == picked) request?.await() else null
        } finally {
            if (transfer === request) cancel()
        }
    }

    fun cancel() {
        thumbnails?.cancel()
        transfer?.cancel()
        thumbnails = null
        transfer = null
        option = null
        shown = null
    }
}