package dev.cordless.loft.ui.screens.home.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import coil3.BitmapImage
import coil3.asDrawable
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Anything of the player's own that can be drawn: a still, a moving picture or a film. */
@Stable
interface MovingPicture {
    val isAnimated: Boolean
    val isReady: Boolean
    val aspect: Float
    fun play(on: Boolean)
    fun close()

    /** Covers the space, or with [whole] shows all of the picture in the middle of it. */
    fun DrawScope.draw(whole: Boolean)
}

/**
 * The pictures behind everything. Every ground that shows the same one shares it: it is read once, two of them on top
 * of each other move as one, and a page that opens finds it there instead of an empty ground.
 */
internal class SharedPictures(private val store: PictureStore, private val main: CoroutineScope) {
    private data class Key(val name: String, val wide: Int, val high: Int, val blur: Int)

    @Stable
    internal inner class Shared(val name: String) {
        var picture by mutableStateOf<MovingPicture?>(null)
        var users = 0
        private var players = 0
        var loading: Job? = null

        fun play(on: Boolean) {
            players += if (on) 1 else -1
            picture?.play(players > 0)
        }

        fun arrived(next: MovingPicture) {
            picture = next
            next.play(players > 0)
        }

        fun close() {
            loading?.cancel()
            picture?.close()
            picture = null
        }
    }

    /** The one used last stands at the end. */
    private val all = LinkedHashMap<Key, Shared>()

    private fun take(context: Context, key: Key): Shared {
        val shared = all.remove(key) ?: Shared(key.name).also { new -> new.loading = main.launch { load(context, key, new) } }
        all[key] = shared
        shared.users++
        return shared
    }

    private fun give(shared: Shared) {
        shared.users--
        val (films, pictures) = all.entries.filter { it.value.users == 0 }.partition { isFilm(it.key.name) }
        (films.dropLast(IDLE_FILMS) + pictures.dropLast(IDLE)).map { it.key }.forEach { key -> all.remove(key)?.close() }
    }

    @Composable
    fun remember(name: String, wide: Int, high: Int, blur: Int): Shared {
        val context = LocalContext.current.applicationContext
        val shared = remember(name, wide, high, blur) { Holder(this, context, Key(name, wide, high, blur)) }.shared
        return shared
    }

    /** Takes a picture as soon as it is needed and gives it back when nobody looks at it any more. */
    private class Holder(private val pictures: SharedPictures, context: Context, key: Key) : androidx.compose.runtime.RememberObserver {
        val shared = pictures.take(context, key)
        override fun onRemembered() = Unit
        override fun onForgotten() = pictures.give(shared)
        override fun onAbandoned() = pictures.give(shared)
    }

    private suspend fun load(context: Context, key: Key, into: Shared) {
        if (isFilm(key.name)) {
            into.arrived(PictureFilm(store.file(key.name), key.wide, key.high, key.blur) { store.report(key.name, PictureProblem.Unreadable) })
            return
        }
        val shrink = blurShrink(key.blur)
        val request = ImageRequest.Builder(context)
            .data(store.file(key.name))
            .size((key.wide / shrink).toInt().coerceAtLeast(1), (key.high / shrink).toInt().coerceAtLeast(1))
            .scale(Scale.FILL)
            .precision(if (key.blur > 0) Precision.EXACT else Precision.INEXACT)
            .allowHardware(key.blur == 0)
            .build()
        when (val result = store.loader.execute(request)) {
            is SuccessResult -> {
                val image = result.image
                val drawable = if (key.blur > 0 && image is BitmapImage) {
                    BitmapDrawable(context.resources, withContext(Dispatchers.Default) { softened(image.bitmap) })
                } else {
                    image.asDrawable(context.resources)
                }
                into.arrived(LoadedPicture(drawable).also { it.attach() })
            }
            is ErrorResult -> store.report(key.name, PictureProblem.Unreadable)
        }
    }

    private companion object {
        /** Enough to change place, or to look at the other screen, without reading anything again. */
        const val IDLE = 3

        /** A film holds on to a decoder, and a device has only a few of those. */
        const val IDLE_FILMS = 1
    }
}

/** Starts and stops [shared] with whoever shows it. It moves while at least one of them wants it to. */
@Composable
internal fun Playing(shared: SharedPictures.Shared, playing: Boolean) = DisposableEffect(shared, playing) {
    if (playing) shared.play(true)
    onDispose { if (playing) shared.play(false) }
}

private fun softened(source: Bitmap): Bitmap {
    val wide = source.width
    val high = source.height
    val pixels = IntArray(wide * high)
    source.copy(Bitmap.Config.ARGB_8888, false).getPixels(pixels, 0, wide, 0, 0, wide, high)
    repeat(2) { soften(pixels, wide, high, SOFTNESS) }
    return Bitmap.createBitmap(pixels, wide, high, Bitmap.Config.ARGB_8888)
}

private const val SOFTNESS = 2

/** The average of every point with its neighbors up to [reach] away, first along the rows and then along the columns. */
internal fun soften(pixels: IntArray, wide: Int, high: Int, reach: Int) {
    val line = IntArray(maxOf(wide, high))
    fun run(from: Int, step: Int, count: Int) {
        for (i in 0 until count) line[i] = pixels[from + i * step]
        for (i in 0 until count) {
            var a = 0; var r = 0; var g = 0; var b = 0
            for (near in i - reach..i + reach) {
                val p = line[near.coerceIn(0, count - 1)]
                a += p ushr 24; r += p shr 16 and 255; g += p shr 8 and 255; b += p and 255
            }
            val n = reach * 2 + 1
            pixels[from + i * step] = (a / n shl 24) or (r / n shl 16) or (g / n shl 8) or b / n
        }
    }
    for (y in 0 until high) run(y * wide, 1, wide)
    for (x in 0 until wide) run(x, wide, high)
}

/**
 * Where a picture stands in a space: covering it, or [whole]. [x] and [y] say which part stays in sight when some of it
 * has to go, from 0 for the left or upper end to 1.
 */
internal class Spot {
    var left = 0f
        private set
    var top = 0f
        private set
    var wide = 0f
        private set
    var high = 0f
        private set

    // Snap the origin and extent separately: a half-pixel crop must not stretch every frame.
    val leftPx get() = left.roundToInt()
    val topPx get() = top.roundToInt()
    val rightPx get() = leftPx + wide.roundToInt()
    val bottomPx get() = topPx + high.roundToInt()

    fun place(roomWide: Float, roomHigh: Float, pictureWide: Float, pictureHigh: Float, whole: Boolean, x: Float = 0.5f, y: Float = 0.5f) {
        val across = roomWide / pictureWide.coerceAtLeast(1f)
        val down = roomHigh / pictureHigh.coerceAtLeast(1f)
        val scale = if (whole) minOf(across, down) else maxOf(across, down)
        wide = pictureWide * scale
        high = pictureHigh * scale
        left = (roomWide - wide) * x
        top = (roomHigh - high) * y
    }
}
