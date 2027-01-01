package dev.cordless.loft.ui.screens.home.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import coil3.ImageLoader
import coil3.gif.AnimatedImageDecoder
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.ui.components.Ground
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.setup.message
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PictureProblem { TooBig, Unreadable, NoPicker }

/** What a picker is asked for, and how large it may be. A film is always short enough to keep a copy of. */
enum class PictureRoom(val stills: Long, val films: Long) { Tile(8L * MB, 0), Ground(24L * MB, 50L * MB) }

private const val MB = 1024 * 1024
private const val FILM = ".film"
private const val HOME = "home"

/** Films are told from pictures by their name, so nobody has to open one to know. */
fun isFilm(name: String) = name.endsWith(FILM)

/** Pictures the player has put on a shelf. Loft keeps its own copy, so moving the original breaks nothing. */
class PictureStore(internal val context: Context, private val main: CoroutineScope, private val folderName: String = HOME) {
    private val folder = context.filesDir.resolve(folderName)
    private val progress = mutableStateMapOf<String, Boolean>()
    private val problems = mutableStateMapOf<String, PictureProblem>()
    private val moving = mutableStateMapOf<String, Boolean>()

    /** How each tile shows its pictures. Only Home has tiles, so the other stores never read a file for it. */
    internal val looks by lazy { PictureLooks(context.filesDir.resolve("$folderName-pictures.json")) }

    internal val shared by lazy { SharedPictures(this, main) }

    val loader: ImageLoader by lazy {
        ImageLoader.Builder(context).components { add(AnimatedImageDecoder.Factory()) }.build()
    }

    fun file(name: String): File = folder.resolve(name)
    fun isBusy(tileId: String) = progress[tileId] == true
    fun problemOf(tileId: String): PictureProblem? = problems[tileId]
    fun report(tileId: String, problem: PictureProblem) { problems[tileId] = problem }
    fun clearProblem(tileId: String) { problems.remove(tileId) }

    /** Several pictures that take turns count as one that moves. */
    fun isAnimated(name: String) = moving[name] == true || looks.takesTurns(name)
    fun noteAnimated(name: String) { moving[name] = true }

    /** Copies the chosen picture in, then hands over its new name. Problems are shown in the tile. */
    fun bring(uri: Uri, tileId: String, room: PictureRoom = PictureRoom.Tile, onReady: (String) -> Unit) {
        problems.remove(tileId)
        progress[tileId] = true
        main.launch {
            val isFilm = withContext(Dispatchers.IO) { context.contentResolver.getType(uri)?.startsWith("video/") == true }
            val name = UUID.randomUUID().toString() + if (isFilm) FILM else ""
            val problem = withContext(Dispatchers.IO) { copyIn(uri, file(name), if (isFilm) room.films else room.stills) }
            progress.remove(tileId)
            if (problem != null) {
                problems[tileId] = problem
                return@launch
            }
            onReady(name)
            if (folderName == HOME) looks.renewed(tileId, name)
        }
    }

    private fun copyIn(uri: Uri, target: File, limit: Long): PictureProblem? {
        folder.mkdirs()
        val problem = try {
            val input = context.contentResolver.openInputStream(uri) ?: return PictureProblem.Unreadable
            val fits = input.use { from -> target.outputStream().use { to -> copyUpTo(limit, from, to) } }
            when {
                !fits -> PictureProblem.TooBig
                !(if (isFilm(target.name)) hasFilm(target) else isPicture(target)) -> PictureProblem.Unreadable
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

    private fun hasFilm(file: File): Boolean = filmOf(file) { it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes" } == true

    /** A small still of a picture or film, for reading its colours. Not for the main thread. */
    fun small(name: String, side: Int): Bitmap? {
        val path = file(name).path
        if (isFilm(name)) return filmOf(file(name)) { it.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, side, side) }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val step = generateSequence(1) { it * 2 }.first { minOf(bounds.outWidth, bounds.outHeight) / (it * 2) < side }
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = step })
    }

    private fun <T> filmOf(file: File, read: (MediaMetadataRetriever) -> T?): T? {
        val film = MediaMetadataRetriever()
        return try {
            film.setDataSource(file.path)
            read(film)
        } catch (e: RuntimeException) {
            DebugLog.add("Pictures", "film cannot be read: ${e.message}")
            null
        } finally {
            film.release()
        }
    }

    /** Deletes pictures nothing uses. Only at start-up, after the saved shelves have loaded. */
    fun sweep(used: Set<String>) {
        main.launch {
            val kept = if (folderName == HOME) used + looks.sweep(used) else used
            withContext(Dispatchers.IO) { folder.listFiles()?.filter { it.name !in kept }?.forEach(File::delete) }
        }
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
