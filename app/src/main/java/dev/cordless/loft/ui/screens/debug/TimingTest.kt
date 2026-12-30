package dev.cordless.loft.ui.screens.debug

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.device.DebugLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Plays a short beep and measures everything an app can measure around it. The tone generator lives
 * on its own single lane, because creating it and starting a tone both wait for the audio system.
 */
class TimingTest(private val main: CoroutineScope, private val background: CoroutineScope) {
    private val lane = Dispatchers.IO.limitedParallelism(1)
    private val handler = Handler(Looper.getMainLooper())
    private var tone: ToneGenerator? = null
    private var prepared = false

    private val recent = mutableStateListOf<LatencySample>()

    /** Newest first, ten at most. */
    val samples: List<LatencySample> get() = recent

    /** True when Android would not give Loft a tone, so only the picture is timed. */
    var noTone by mutableStateOf(false)
        private set

    fun prepare() {
        if (prepared) return
        prepared = true
        background.launch(lane) {
            if (tone != null) return@launch
            tone = try {
                ToneGenerator(AudioManager.STREAM_MUSIC, TONE_VOLUME)
            } catch (e: RuntimeException) {
                DebugLog.add("Timing", "no tone generator: ${e.message}")
                null
            }
            noTone = tone == null
        }
    }

    fun release() {
        if (!prepared) return
        prepared = false
        background.launch(lane) {
            tone?.release()
            tone = null
        }
    }

    /** Call this first thing on the press; [pressUptime] is the time Android stamped on it. */
    fun run(pressUptime: Long) {
        val received = System.nanoTime()
        val press = freshPress(pressUptime, SystemClock.uptimeMillis())
        prepare()

        val sound = CompletableDeferred<Float?>()
        background.launch(lane) {
            val started = tone?.startTone(ToneGenerator.TONE_PROP_BEEP, TONE_MS) == true
            sound.complete(if (started) msBetween(received, System.nanoTime()) else null)
        }
        val frame = CompletableDeferred<Long>()
        Choreographer.getInstance().postFrameCallback {
            // A message at the front of the queue runs once this frame has been laid out and drawn.
            handler.postAtFrontOfQueue { frame.complete(System.nanoTime()) }
        }
        main.launch {
            val drawn = frame.await()
            recent.add(
                0,
                LatencySample(
                    pressToLoft = press?.let { msSincePress(it, received) },
                    loftToSound = sound.await(),
                    pressToFrame = press?.let { msSincePress(it, drawn) },
                ),
            )
            if (recent.size > SAMPLES) recent.removeAt(recent.lastIndex)
        }
    }

    companion object {
        const val SAMPLES = 10
        private const val TONE_VOLUME = 70
        private const val TONE_MS = 60
    }
}
