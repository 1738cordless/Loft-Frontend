package dev.cordless.loft.core.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundCueTest {
    @Test
    fun `movement stays softer than actions and keeps its small pitch variation bounded`() {
        val move = SoundCue.Move
        for (cue in SoundCue.entries) {
            if (cue != move) assertTrue(move.volumeAt(10) < cue.volumeAt(10))
        }
        assertEquals(0.55f, move.volumeAt(10), 0.001f)
        repeat(64) { assertTrue(move.playbackRate() in 0.95f..0.99f) }
    }

    @Test
    fun `confirm is brighter and back is lower at the same level`() {
        assertTrue(SoundCue.Select.playbackRate() > 1f)
        assertTrue(SoundCue.Back.playbackRate() < 1f)
        assertEquals(SoundCue.Select.volumeAt(7), SoundCue.Back.volumeAt(7), 0f)
    }

    @Test
    fun `all cues respect mute and the squared slider without exceeding full volume`() {
        for (cue in SoundCue.entries) {
            val full = cue.volumeAt(10)
            assertTrue(full > 0f && full <= 1f)
            assertEquals(0f, cue.volumeAt(-1), 0f)
            assertEquals(0f, cue.volumeAt(0), 0f)
            assertEquals(full * 0.25f, cue.volumeAt(5), 0.0001f)
            assertEquals(full, cue.volumeAt(99), 0f)
        }
    }

    @Test
    fun `intro keeps the tuning supplied by its timeline`() {
        assertEquals(1.498f, SoundCue.Knock.playbackRate(1.498f), 0f)
        assertEquals(1f, SoundCue.Click.playbackRate(), 0f)
    }
}