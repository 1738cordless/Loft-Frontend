package dev.cordless.loft.core.feedback

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.VibrationEffect.Composition.PRIMITIVE_CLICK
import android.os.VibrationEffect.Composition.PRIMITIVE_LOW_TICK
import android.os.VibrationEffect.Composition.PRIMITIVE_TICK
import android.os.Vibrator
import android.os.VibratorManager
import dev.cordless.loft.core.settings.HapticLevel
import dev.cordless.loft.core.settings.LoftSettings

enum class HapticCue { Move, Select, Launch, Edit, Error }

/** Short, crisp ticks. Light leaves out the tick on every move; Full includes it. */
class Haptics(context: Context, private val settings: () -> LoftSettings) {
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    val isSupported = vibrator.hasVibrator()
    val isCrisp = vibrator.areAllPrimitivesSupported(PRIMITIVE_TICK, PRIMITIVE_CLICK)
    private val hasLowTick = Build.VERSION.SDK_INT >= 31 && vibrator.areAllPrimitivesSupported(PRIMITIVE_LOW_TICK)

    private val effects: Map<HapticCue, VibrationEffect> = HapticCue.entries.associateWith(::build)
    private var lastMove = 0L

    fun play(cue: HapticCue) {
        val level = settings().haptics
        if (!isSupported || level == HapticLevel.Off) return
        if (cue == HapticCue.Move) {
            if (level != HapticLevel.Full) return
            val now = SystemClock.uptimeMillis()
            if (now - lastMove < MIN_MOVE_GAP) return
            lastMove = now
        }
        vibrator.vibrate(effects.getValue(cue))
    }

    private fun build(cue: HapticCue): VibrationEffect = when (cue) {
        HapticCue.Move -> primitive(PRIMITIVE_TICK, 0.4f) ?: preset(VibrationEffect.EFFECT_TICK)
        HapticCue.Select -> primitive(PRIMITIVE_CLICK, 0.7f) ?: preset(VibrationEffect.EFFECT_CLICK)
        HapticCue.Launch -> if (isCrisp) {
            VibrationEffect.startComposition()
                .addPrimitive(PRIMITIVE_CLICK, 1f)
                .addPrimitive(PRIMITIVE_TICK, 0.5f, 60)
                .compose()
        } else {
            preset(VibrationEffect.EFFECT_HEAVY_CLICK)
        }
        HapticCue.Edit -> if (hasLowTick) {
            VibrationEffect.startComposition().addPrimitive(PRIMITIVE_LOW_TICK).compose()
        } else {
            preset(VibrationEffect.EFFECT_TICK)
        }
        HapticCue.Error -> preset(VibrationEffect.EFFECT_DOUBLE_CLICK)
    }

    private fun primitive(id: Int, scale: Float): VibrationEffect? =
        if (isCrisp) VibrationEffect.startComposition().addPrimitive(id, scale).compose() else null

    private fun preset(id: Int) = VibrationEffect.createPredefined(id)

    private companion object {
        const val MIN_MOVE_GAP = 1000L / 12
    }
}
