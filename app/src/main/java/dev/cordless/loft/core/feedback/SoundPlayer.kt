package dev.cordless.loft.core.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import androidx.annotation.RawRes
import dev.cordless.loft.R
import dev.cordless.loft.core.settings.LoftSettings
import kotlin.math.pow
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Loft's sound map: one short cue for each thing that can happen. Made by tools/build_sounds.py. */
enum class SoundCue(
    @param:RawRes val file: Int,
    private val gain: Float = 1f,
    private val rate: Float = 1f,
) {
    Move(R.raw.move, gain = 0.55f, rate = 0.97f),
    Edge(R.raw.move_edge),
    Select(R.raw.select, gain = 0.90f, rate = 1.06f),
    Back(R.raw.back, gain = 0.90f, rate = 0.94f),
    Open(R.raw.open),
    Close(R.raw.close),
    ChangeTab(R.raw.change_tab),
    Launch(R.raw.launch),
    ToggleOn(R.raw.toggle_on),
    ToggleOff(R.raw.toggle_off),
    EditOn(R.raw.edit_on),
    EditOff(R.raw.edit_off),
    Swap(R.raw.swap_screens),
    Error(R.raw.error),
    Notify(R.raw.notify),
    Knock(R.raw.knock),
    Click(R.raw.click);

    /** Square the slider before applying the cue mix, so the balance holds at every level. */
    internal fun volumeAt(level: Int): Float {
        val slider = level.coerceIn(0, 10) / 10f
        return slider * slider * gain
    }

    internal fun playbackRate(tuned: Float = 1f): Float =
        if (this == Move) rate * (0.98f + Random.nextFloat() * 0.04f) else rate * tuned
}

/** At most 12 ticks per second: every other 45 ms repeat, fewer during input bursts. */
class MoveLimiter(private val fastGapMs: Long = 84) {
    private var lastMove = Long.MIN_VALUE / 2
    private var lastTick = Long.MIN_VALUE / 2

    /** The gain for this move, or null to stay silent. */
    fun gainFor(now: Long): Float? {
        val fast = now - lastMove < fastGapMs
        lastMove = now
        if (now - lastTick < fastGapMs) return null
        lastTick = now
        return if (fast) FAST_GAIN else 1f
    }

    private companion object {
        /** -4 dB. */
        val FAST_GAIN = 10f.pow(-4f / 20f)
    }
}

class SoundPlayer(context: Context, scope: CoroutineScope, private val settings: () -> LoftSettings) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val loaded = java.util.concurrent.ConcurrentHashMap<SoundCue, Int>()
    private val ready = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
    private val limiter = MoveLimiter()
    private var quietUntil = 0L

    init {
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) ready += id }
        scope.launch { SoundCue.entries.forEach { loaded[it] = pool.load(context, it.file, 1) } }
    }

    val loadedCount get() = ready.size
    fun isLoaded() = ready.size == SoundCue.entries.size

    /** Returns true when a sound was handed to the audio system. */
    fun play(cue: SoundCue, tuned: Float = 1f): Boolean {
        val now = SystemClock.uptimeMillis()
        val current = settings()
        if (!current.soundsOn || current.soundVolume <= 0 || now < quietUntil) return false
        val id = loaded[cue]?.takeIf { it in ready } ?: return false
        val repeatGain = if (cue == SoundCue.Move) limiter.gainFor(now) ?: return false else 1f
        val volume = cue.volumeAt(current.soundVolume) * repeatGain
        return pool.play(id, volume, volume, 1, 0, cue.playbackRate(tuned)) != 0
    }

    /** Nothing plays just after coming back from another app. */
    fun hush(millis: Long = 300) {
        quietUntil = SystemClock.uptimeMillis() + millis
    }
}
