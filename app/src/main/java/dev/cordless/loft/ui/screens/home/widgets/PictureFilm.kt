package dev.cordless.loft.ui.screens.home.widgets

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.HardwareBuffer
import android.media.Image
import android.media.ImageReader
import android.media.MediaPlayer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.screens.setup.message
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.exp

/**
 * A short film of the player's own, without sound and over and over. Android's own player decodes it, the graphics
 * chip makes each picture as small as it is shown, and from there it is drawn like any other picture: as often as
 * needed, under a shade, and in the middle of a transition. All of it happens on a thread of its own.
 */
internal class PictureFilm(file: File, private val widthPx: Int, private val heightPx: Int, private val blur: Int, private val onBroken: () -> Unit) : MovingPicture {
    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("loft film").apply { start() }
    private val work = Handler(thread.looper)
    private val machine = FilmMachine(file)

    private var picture by mutableStateOf<Bitmap?>(null)
    private var frame by mutableIntStateOf(0)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val to = RectF()
    private val spot = Spot()

    override val isAnimated get() = true
    override val isReady get() = picture != null
    override val aspect get() = picture?.let { it.width.toFloat() / it.height } ?: 1f

    init { work.post(machine::open) }

    override fun play(on: Boolean) { work.post { machine.play(on) } }

    override fun close() {
        work.post(machine::close)
        // The player has a last few words for its thread after it was let go.
        main.postDelayed(thread::quitSafely, GOODBYE)
    }

    override fun DrawScope.draw(whole: Boolean) {
        frame
        val picture = picture ?: return
        spot.place(size.width, size.height, picture.width.toFloat(), picture.height.toFloat(), whole)
        to.set(spot.left, spot.top, spot.left + spot.wide, spot.top + spot.high)
        drawIntoCanvas { it.nativeCanvas.drawBitmap(picture, null, to, paint) }
    }

    /** Everything here runs on [thread]. */
    private inner class FilmMachine(private val file: File) {
        private var player: MediaPlayer? = null
        private var reader: ImageReader? = null
        private var texture: SurfaceTexture? = null
        private var surface: Surface? = null
        private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var context: EGLContext = EGL14.EGL_NO_CONTEXT
        private var target: EGLSurface = EGL14.EGL_NO_SURFACE
        private var program = 0
        private val turn = FloatArray(16)
        private var isPrepared = false
        private var wanted = false
        private var lastDrawn = 0L

        /** The last few pictures stay untouched, because one of them may still be on its way to the screen. */
        private val kept = ArrayDeque<Image>()

        fun open() {
            try {
                player = MediaPlayer().apply {
                    setDataSource(file.path)
                    setVolume(0f, 0f)
                    isLooping = true
                    setOnErrorListener { _, what, extra -> fail("error $what $extra"); true }
                    setOnPreparedListener { start(it) }
                    prepareAsync()
                }
            } catch (e: IOException) {
                fail(e.message)
            } catch (e: IllegalStateException) {
                fail(e.message)
            }
        }

        private fun start(player: MediaPlayer) {
            if (player.videoWidth <= 0 || player.videoHeight <= 0) return fail("no picture")
            val (wide, high) = filmSize(player.videoWidth, player.videoHeight, widthPx, heightPx, blur)
            if (!openScreen(wide, high)) return fail("no drawing surface")
            val names = IntArray(1)
            GLES20.glGenTextures(1, names, 0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, names[0])
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            texture = SurfaceTexture(names[0]).apply { setOnFrameAvailableListener({ arrived() }, work) }
            surface = Surface(texture).also(player::setSurface)
            isPrepared = true
            // Shows its first picture even if it may not move.
            player.seekTo(0)
            if (wanted) player.start()
        }

        fun play(on: Boolean) {
            wanted = on
            val player = player?.takeIf { isPrepared } ?: return
            if (on && !player.isPlaying) player.start() else if (!on && player.isPlaying) player.pause()
        }

        private fun arrived() {
            val texture = texture ?: return
            texture.updateTexImage()
            val now = SystemClock.uptimeMillis()
            // Thirty pictures a second are plenty behind a menu.
            if (isReady && now - lastDrawn < SHORTEST) return
            lastDrawn = now
            texture.getTransformMatrix(turn)
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "turn"), 1, false, turn, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            EGL14.eglSwapBuffers(display, target)
        }

        private fun drawn(reader: ImageReader) {
            val image = try { reader.acquireLatestImage() } catch (_: IllegalStateException) { null } ?: return
            kept.addLast(image)
            while (kept.size > KEPT) kept.removeFirst().close()
            val buffer = image.hardwareBuffer ?: return
            val next = Bitmap.wrapHardwareBuffer(buffer, ColorSpace.get(ColorSpace.Named.SRGB))
            buffer.close()
            if (next != null) main.post {
                picture = next
                frame++
            }
        }

        private fun openScreen(wide: Int, high: Int): Boolean {
            val usage = HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT
            val reader = ImageReader.newInstance(wide, high, PixelFormat.RGBA_8888, KEPT + 2, usage).also { reader = it }
            reader.setOnImageAvailableListener(::drawn, work)
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) return false
            val wishes = intArrayOf(
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            if (!EGL14.eglChooseConfig(display, wishes, 0, configs, 0, 1, IntArray(1), 0) || configs[0] == null) return false
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            target = EGL14.eglCreateWindowSurface(display, configs[0], reader.surface, intArrayOf(EGL14.EGL_NONE), 0)
            if (!EGL14.eglMakeCurrent(display, target, target, context)) return false
            GLES20.glViewport(0, 0, wide, high)
            program = GLES20.glCreateProgram()
            for ((type, words) in listOf(GLES20.GL_VERTEX_SHADER to CORNERS, GLES20.GL_FRAGMENT_SHADER to if (blur > 0) SOFT else SHARP)) {
                val shader = GLES20.glCreateShader(type)
                GLES20.glShaderSource(shader, words)
                GLES20.glCompileShader(shader)
                GLES20.glAttachShader(program, shader)
            }
            GLES20.glLinkProgram(program)
            GLES20.glUseProgram(program)
            val at = GLES20.glGetAttribLocation(program, "at")
            GLES20.glEnableVertexAttribArray(at)
            GLES20.glVertexAttribPointer(at, 2, GLES20.GL_FLOAT, false, 0, Square)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "grain"), 1f / wide, 1f / high)
            return GLES20.glGetError() == GLES20.GL_NO_ERROR
        }

        private fun fail(why: String?) {
            DebugLog.add("Pictures", "film cannot be shown: $why")
            main.post(onBroken)
        }

        fun close() {
            reader?.setOnImageAvailableListener(null, null)
            player?.release()
            player = null
            surface?.release()
            texture?.release()
            texture = null
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (target != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, target)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            }
            kept.forEach(Image::close)
            kept.clear()
            reader?.close()
        }
    }

    private companion object {
        const val SHORTEST = 30L
        const val KEPT = 3
        const val GOODBYE = 500L

        val Square: FloatBuffer = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
            position(0)
        }

        const val CORNERS = """
            attribute vec2 at; uniform mat4 turn; varying vec2 from;
            void main() { gl_Position = vec4(at, 0.0, 1.0); from = (turn * vec4(at * 0.5 + 0.5, 0.0, 1.0)).xy; }
        """
        const val SHARP = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float; varying vec2 from; uniform samplerExternalOES film;
            void main() { gl_FragColor = vec4(texture2D(film, from).rgb, 1.0); }
        """

        /** Twenty-five looks around each point, the nearer ones counting more. The picture is tiny here, so it costs nothing. */
        const val SOFT = """
            #extension GL_OES_EGL_image_external : require
            precision highp float; varying vec2 from; uniform samplerExternalOES film; uniform vec2 grain;
            void main() {
              vec3 sum = vec3(0.0); float all = 0.0;
              for (int x = -2; x <= 2; x++) for (int y = -2; y <= 2; y++) {
                float w = exp(-float(x * x + y * y) * 0.28);
                sum += texture2D(film, from + vec2(float(x), float(y)) * grain * 1.3).rgb * w; all += w;
              }
              gl_FragColor = vec4(sum / all, 1.0);
            }
        """
    }
}

/** How large each picture of a film is made: enough for the screen, never more than it has, and tiny when it is out of focus. */
internal fun filmSize(wide: Int, high: Int, roomWide: Int, roomHigh: Int, blur: Int): Pair<Int, Int> {
    val cover = maxOf(roomWide.toFloat() / wide, roomHigh.toFloat() / high).coerceAtMost(1f) / blurShrink(blur)
    return (wide * cover).toInt().coerceAtLeast(MIN_FILM) to (high * cover).toInt().coerceAtLeast(MIN_FILM)
}

private const val MIN_FILM = 16

/** By how much a picture shrinks before it is softened: the smaller it is, the softer it gets. */
internal fun blurShrink(blur: Int): Float = if (blur <= 0) 1f else 2f + blur * 1.4f
