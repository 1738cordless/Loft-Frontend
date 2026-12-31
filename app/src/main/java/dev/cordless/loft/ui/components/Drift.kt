package dev.cordless.loft.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.ui.theme.Motion

/** False while nobody is looking at Loft, behind a game or left alone, so nothing moves for no one. */
internal val LocalDrift = staticCompositionLocalOf { true }

/**
 * How far a print that repeats after [pitch] has moved, from 0 to 1, over and over. All grounds read the same
 * clock, so two of them on top of each other never come apart. Stopping leaves it where it is.
 */
@Composable
internal fun drifted(moves: Boolean, pitch: Dp): () -> Float {
    val round = pitch.value * Motion.DRIFT
    val at = remember(round) { mutableFloatStateOf(DriftClock.shareOf(round)) }
    LaunchedEffect(moves, round) {
        while (moves) withFrameNanos {
            DriftClock.tick(it / 1_000_000)
            at.floatValue = DriftClock.shareOf(round)
        }
    }
    return at::floatValue
}

private object DriftClock {
    /** For how many milliseconds something has been moving. */
    private var moved = 0L
    private var last = 0L

    fun tick(now: Long) {
        // After a pause it goes on from where it stood.
        moved += (now - last).coerceIn(0, LONGEST)
        last = now
    }

    fun shareOf(round: Float) = ((moved % round.toDouble()) / round).toFloat()

    private const val LONGEST = 50L
}
