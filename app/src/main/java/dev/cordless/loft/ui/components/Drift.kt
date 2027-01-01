package dev.cordless.loft.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.ui.theme.Motion
import kotlinx.coroutines.delay

/** False while nobody is looking at Loft, behind a game or left alone, so nothing moves for no one. */
internal val LocalDrift = staticCompositionLocalOf { true }

/**
 * How far a print that repeats after [pitch] has moved, from 0 to 1, over and over. All grounds read the same
 * clock, so two of them on top of each other never come apart. Stopping leaves it where it is.
 */
@Composable
internal fun drifted(moves: Boolean, pitch: Dp): () -> Float {
    val seconds = groundSeconds(moves, DriftClock.PRINT)
    val round = pitch.value * Motion.DRIFT / 1000.0
    return { ((seconds() % round) / round).toFloat() }
}

/**
 * For how many seconds the ground has been moving at [pace]. Only drawing reads it, so a step never composes
 * anything, and it steps about thirty times a second however fast the screen is. It comes to rest gently.
 */
@Composable
internal fun groundSeconds(moves: Boolean, pace: Int): () -> Double {
    val clock = remember { GroundClock(pace) }
    clock.follow(pace)
    LaunchedEffect(moves, pace) {
        if (pace == 0) return@LaunchedEffect
        if (moves) {
            while (true) {
                clock.step(speed = 1.0)
                delay(DriftClock.BETWEEN)
            }
        }
        // Left alone, it slows down instead of freezing in the middle of a move.
        if (clock.hasMoved) for (i in DriftClock.REST_STEPS downTo 1) {
            clock.step(speed = i / (DriftClock.REST_STEPS + 1.0))
            delay(DriftClock.BETWEEN)
        }
        clock.hasMoved = false
    }
    return clock.read
}

private class GroundClock(private var pace: Int) {
    private var frame by mutableLongStateOf(0L)
    var hasMoved = false

    /** One function for as long as the ground is there, so handing it on never counts as a change. */
    val read: () -> Double = {
        frame
        DriftClock.secondsAt(pace)
    }

    /** Another pace goes on from where the last one stood, so nothing jumps while it is being chosen. */
    fun follow(next: Int) {
        if (next == pace) return
        DriftClock.goOn(pace, next)
        pace = next
    }

    suspend fun step(speed: Double) = withFrameNanos {
        DriftClock.tick(pace, it / 1_000_000, speed)
        frame = it
        hasMoved = true
    }
}

/** One clock for every pace a theme can have, shared by both screens. They start at a moment that looks good standing still. */
internal object DriftClock {
    /** The place of the print, which has a pace of its own. */
    const val PRINT = ThemeRecipe.STEPS + 1

    /** Milliseconds to sleep after a step. With the wait for the next frame it makes one of about 33. */
    const val BETWEEN = 24L
    const val REST_STEPS = 36
    private const val LONGEST = 100L
    private const val FIRST_LOOK = 47.0

    private val moved = DoubleArray(PRINT + 1) { if (it == PRINT) 0.0 else FIRST_LOOK }
    private val last = LongArray(PRINT + 1)

    fun tick(pace: Int, now: Long, speed: Double) {
        // After a pause it goes on from where it stood, and a second ground in the same frame adds nothing.
        moved[pace] += (now - last[pace]).coerceIn(0, LONGEST) / 1000.0 * speed * rateOf(pace)
        last[pace] = now
    }

    fun secondsAt(pace: Int) = moved[pace]

    fun goOn(from: Int, to: Int) { moved[to] = moved[from] }

    private fun rateOf(pace: Int) = if (pace == PRINT) 1.0 else pace / ThemeRecipe.PACE.toDouble()
}
