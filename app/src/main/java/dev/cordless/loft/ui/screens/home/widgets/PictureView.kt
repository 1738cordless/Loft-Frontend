package dev.cordless.loft.ui.screens.home.widgets

import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.coerceAtLeast
import coil3.asDrawable
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Precision
import coil3.size.Scale
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.theme.Motion

/** A decoded picture that asks to be drawn again whenever its next frame is due. */
@Stable
class LoadedPicture(private val drawable: Drawable) : Drawable.Callback, MovingPicture {
    private val clock = Handler(Looper.getMainLooper())
    private var frame by mutableIntStateOf(0)
    private val animation = drawable as? Animatable
    private val spot = Spot()
    override val isAnimated get() = animation != null
    override val isReady get() = true
    override val aspect = drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight.coerceAtLeast(1)
    val widthPx get() = drawable.intrinsicWidth

    fun attach() { drawable.callback = this }

    override fun play(on: Boolean) {
        val animation = animation ?: return
        if (on == animation.isRunning) return
        if (on) animation.start() else animation.stop()
    }

    fun detach() {
        play(false)
        clock.removeCallbacksAndMessages(null)
        drawable.callback = null
    }

    override fun close() = detach()

    override fun DrawScope.draw(whole: Boolean) = draw(whole, 0.5f, 0.5f)

    /** Fills the space, or shows [whole] of it. [x] and [y] say which part stays in sight when some has to go. */
    fun DrawScope.draw(whole: Boolean, x: Float, y: Float) {
        frame
        spot.place(size.width, size.height, drawable.intrinsicWidth.toFloat(), drawable.intrinsicHeight.toFloat(), whole, x, y)
        drawable.setBounds(spot.left.toInt(), spot.top.toInt(), (spot.left + spot.wide + 1).toInt(), (spot.top + spot.high + 1).toInt())
        drawIntoCanvas { drawable.draw(it.nativeCanvas) }
    }

    override fun invalidateDrawable(who: Drawable) { frame++ }
    override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) { clock.postAtTime(what, who, `when`) }
    override fun unscheduleDrawable(who: Drawable, what: Runnable) = clock.removeCallbacks(what, who)
}

/** Decodes [name] at the size it is shown. Null until it is ready. */
@Composable
fun rememberPicture(
    store: PictureStore,
    name: String,
    widthPx: Int,
    heightPx: Int,
    fill: Boolean,
    onUnreadable: () -> Unit,
): LoadedPicture? {
    val context = LocalContext.current
    val resources = LocalResources.current
    var picture by remember(name) { mutableStateOf<LoadedPicture?>(null) }
    LaunchedEffect(name, widthPx, heightPx) {
        val request = ImageRequest.Builder(context)
            .data(store.file(name))
            .size(widthPx, heightPx)
            .scale(if (fill) Scale.FILL else Scale.FIT)
            .precision(Precision.INEXACT)
            .build()
        when (val result = store.loader.execute(request)) {
            is SuccessResult -> picture = LoadedPicture(result.image.asDrawable(resources)).also {
                if (it.isAnimated) store.noteAnimated(name)
            }
            is ErrorResult -> onUnreadable()
        }
    }
    val shown = picture
    DisposableEffect(shown) {
        shown?.attach()
        onDispose { shown?.detach() }
    }
    return shown
}

@Composable
fun PictureView(picture: LoadedPicture?, playing: Boolean, modifier: Modifier = Modifier, whole: Boolean = false, x: Float = 0.5f, y: Float = 0.5f) {
    LaunchedEffect(picture, playing) { picture?.play(playing) }
    val alpha by animateFloatAsState(if (picture == null) 0f else 1f, Motion.fast(), label = "picture")
    Box(
        modifier
            .graphicsLayer { this.alpha = alpha }
            .drawBehind { picture?.run { draw(whole, x, y) } },
    )
}
