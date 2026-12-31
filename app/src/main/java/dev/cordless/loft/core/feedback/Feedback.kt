package dev.cordless.loft.core.feedback

import dev.cordless.loft.core.input.PadResult

/** One result, one sound, one haptic. Nothing else in Loft plays navigation feedback. */
class Feedback(val sounds: SoundPlayer, val haptics: Haptics) {
    fun play(result: PadResult) {
        when (result) {
            PadResult.Ignored, PadResult.Quiet -> Unit
            PadResult.Moved -> cue(SoundCue.Move, HapticCue.Move)
            PadResult.Edge -> cue(SoundCue.Edge, null)
            PadResult.Selected -> cue(SoundCue.Select, HapticCue.Select)
            PadResult.Opened -> cue(SoundCue.Open, HapticCue.Select)
            PadResult.Closed -> cue(SoundCue.Close, null)
            PadResult.WentBack -> cue(SoundCue.Back, null)
            PadResult.TabChanged -> cue(SoundCue.ChangeTab, HapticCue.Move)
            PadResult.ToggledOn -> cue(SoundCue.ToggleOn, HapticCue.Select)
            PadResult.ToggledOff -> cue(SoundCue.ToggleOff, HapticCue.Select)
            PadResult.EditOn -> cue(SoundCue.EditOn, HapticCue.Edit)
            PadResult.EditOff -> cue(SoundCue.EditOff, HapticCue.Edit)
            PadResult.Swapped -> cue(SoundCue.Swap, HapticCue.Select)
            PadResult.Launched -> cue(SoundCue.Launch, HapticCue.Launch)
            PadResult.Failed -> cue(SoundCue.Error, HapticCue.Error)
        }
    }

    /** A sound of the opening, with a light tap for it. */
    fun beat(sound: SoundCue, tuned: Float) {
        sounds.play(sound, tuned)
        haptics.play(if (sound == SoundCue.Click) HapticCue.Select else HapticCue.Move)
    }

    private fun cue(sound: SoundCue, haptic: HapticCue?) {
        sounds.play(sound)
        haptic?.let(haptics::play)
    }
}
