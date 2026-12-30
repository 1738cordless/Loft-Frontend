package dev.cordless.loft.ui.screens.home.widgets

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import coil3.ImageLoader
import coil3.gif.AnimatedImageDecoder
import dev.cordless.loft.core.device.DebugLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

enum class PictureProblem { TooBig, Unreadable, NoPicker }

/** Pictures the player has put on a shelf. Loft keeps its own copy, so moving the original breaks nothing. */
class PictureStore(private val context: Context, private val main: CoroutineScope, folderName: String = "home") {
    private val folder = context.filesDir.resolve(folderName)
    private val progress = mutableStateMapOf<String, Boolean>()
    private val problems = mutableStateMapOf<String, PictureProblem>()
    private val moving = mutableStateMapOf<String, Boolean>()

    val loader: ImageLoader by lazy {
        ImageLoader.Builder(context).components { add(AnimatedImageDecoder.Factory()) }.build()
    }

    fun file(name: String): File = folder.resolve(name)
    fun isBusy(tileId: String) = progress[tileId] == true
    fun problemOf(tileId: String): PictureProblem? = problems[tileId]
    fun report(tileId: String, problem: PictureProblem) { problems[tileId] = problem }
    fun clearProblem(tileId: String) { problems.remove(tileId) }

    fun isAnimated(name: String) = moving[name] == true
    fun noteAnimated(name: String) { moving[name] = true }

    /** Copies the chosen picture in, then hands over its new name. Problems are shown in the tile. */
    fun bring(uri: Uri, tileId: String, onReady: (String) -> Unit) {
        problems.remove(tileId)
        progress[tileId] = true
        main.launch {
            val name = UUID.randomUUID().toString()
            val problem = withContext(Dispatchers.IO) { copyIn(uri, file(name)) }
            progress.remove(tileId)
            if (problem == null) onReady(name) else problems[tileId] = problem
        }
    }

    private fun copyIn(uri: Uri, target: File): PictureProblem? {
        folder.mkdirs()
        val problem = try {
            val input = context.contentResolver.openInputStream(uri) ?: return PictureProblem.Unreadable
            val fits = input.use { from -> target.outputStream().use { to -> copyUpTo(LIMIT, from, to) } }
            when {
                !fits -> PictureProblem.TooBig
                !isPicture(target) -> PictureProblem.Unreadable
                else -> null
            }
        } catch (e: IOException) {
            DebugLog.add("Pictures", "copy failed: ${e.message}")
            PictureProblem.Unreadable
        } catch (e: SecurityException) {
            DebugLog.add("Pictures", "no access: ${e.message}")
            PictureProblem.Unreadable
        }
        if (problem != null) target.delete()
        return problem
    }

    private fun isPicture(file: File): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        return bounds.outWidth > 0 && bounds.outHeight > 0
    }

    /** Deletes pictures nothing uses. Only at start-up, after the saved shelves have loaded. */
    fun sweep(used: Set<String>) {
        folder.listFiles()?.filter { it.name !in used }?.forEach(File::delete)
    }

    private companion object {
        const val LIMIT = 8L * 1024 * 1024
    }
}

/** Copies at most [limit] bytes. False when there was more, whatever size the source claimed to be. */
fun copyUpTo(limit: Long, from: InputStream, to: OutputStream): Boolean {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var copied = 0L
    while (true) {
        val read = from.read(buffer)
        if (read < 0) return true
        copied += read
        if (copied > limit) return false
        to.write(buffer, 0, read)
    }
}

/** At most [limit] pictures move at once: the focused one first, then in the order they stand. */
fun choosePlaying(animated: List<String>, focused: String?, limit: Int): Set<String> =
    (listOfNotNull(focused.takeIf { it in animated }) + animated).distinct().take(limit).toSet()
