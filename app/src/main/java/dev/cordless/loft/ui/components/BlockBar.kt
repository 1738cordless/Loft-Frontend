package dev.cordless.loft.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Turns progress that arrives in jumps into a bar that moves steadily and never goes back. Only drawing
 * reads it, so a moving bar recomposes nothing. One of these can feed a bar on each screen.
 */
@Stable
class BlockProgress {
    /** 0 to 1: how far the bar has come. */
    var shown by mutableFloatStateOf(0f)
        private set

    /** Seconds since it began. It drives the light that runs through the blocks. */
    var clock by mutableFloatStateOf(0f)
        private set

    /** 0 while nobody knows how much there is, 1 once the bar really fills. */
    var known by mutableFloatStateOf(0f)
        private set

    private var speed = 0f

    /**
     * [target] is the real progress, or null when that is not known yet. Between two reports the bar may
     * creep on towards [reach], where the part being worked on now ends, but it does not get there.
     */
    fun step(seconds: Float, target: Float?, reach: Float? = null) {
        val dt = seconds.coerceIn(0f, LONGEST_FRAME)
        clock += dt
        if (target == null) return
        known = (known + dt / KNOWN_IN).coerceAtMost(1f)
        val goal = target.coerceIn(0f, 1f)
        val left = goal - shown
        val wanted = when {
            left > 0f -> (left * CATCHES_UP).coerceIn(SLOWEST, FASTEST)
            reach != null -> ((reach.coerceIn(0f, 1f) - shown) * CREEPS).coerceAtLeast(0f)
            else -> 0f
        }
        // Speed itself changes smoothly, so the bar never starts or stops with a jerk.
        speed += (wanted - speed) * (dt * EVENS_OUT).coerceAtMost(1f)
        val furthest = maxOf(shown, goal, minOf(1f, reach ?: 0f))
        shown = (shown + speed * dt).coerceIn(shown, furthest)
        if (goal >= 1f && 1f - shown < LAST_BIT) shown = 1f
    }

    private companion object {
        const val LONGEST_FRAME = 0.1f
        const val KNOWN_IN = 0.3f
        const val CATCHES_UP = 7f
        const val SLOWEST = 0.45f
        const val FASTEST = 2f
        const val CREEPS = 0.12f
        const val EVENS_OUT = 12f
        const val LAST_BIT = 0.002f
    }
}

/** How many blocks have been dropped in at this point. The last one falls just before the end. */
internal fun blocksDropped(shown: Float, count: Int): Int =
    if (shown >= 1f) count else floor(shown.coerceAtLeast(0f) * count + 0.5f).toInt().coerceAtMost(count - 1)

/** How bright a block is while the light passes, 0 to 1. The light runs from the first block out past the last. */
internal fun lightOn(block: Int, count: Int, clock: Float): Float {
    val head = clock * LIGHT_SPEED % (count + LIGHT_LENGTH)
    val behind = head - block
    return if (behind < 0f || behind > LIGHT_LENGTH) 0f else sin(behind / LIGHT_LENGTH * PI.toFloat()).coerceAtLeast(0f)
}

/** Remembers when each block was dropped, and says how far it has fallen. */
internal class Drops(val count: Int) {
    private val since = FloatArray(count) { -1f }
    private var dropped = 0

    fun update(shown: Float, clock: Float) {
        val now = blocksDropped(shown, count)
        // Blocks that are due in the same moment still fall one after another.
        var next = clock
        for (i in dropped until now) {
            val before = if (i > 0) since[i - 1] else -1f
            next = if (before < 0f) clock else maxOf(clock, before + APART)
            since[i] = next
        }
        if (now > dropped) dropped = now
    }

    /** 0 above the bar, 1 when it has landed; null when its turn has not come. */
    fun fallen(block: Int, clock: Float): Float? {
        val from = since[block]
        if (from < 0f || clock < from) return null
        return ((clock - from) / FALL).coerceIn(0f, 1f)
    }

    internal companion object {
        const val APART = 0.025f
        const val FALL = 0.24f
    }
}

private const val LIGHT_SPEED = 13f
private const val LIGHT_LENGTH = 6f

/**
 * Loft's one progress bar: a trough that square blocks drop into, one after another, in the two colours
 * of the outline. A light keeps running through it, so it is alive even when the next block is far off.
 */
@Composable
fun BlockBar(progress: BlockProgress, modifier: Modifier = Modifier, height: Dp = Size.blockBar) {
    val colors = Loft.colors
    val reduced = Loft.reduceMotion
    val spoken by remember(progress) {
        derivedStateOf { if (progress.known > 0f) (progress.shown * SPOKEN_STEPS).toInt() / SPOKEN_STEPS.toFloat() else null }
    }
    val said = spoken
    Box(
        modifier
            .then(if (said == null) Modifier.progressSemantics() else Modifier.progressSemantics(said))
            .fillMaxWidth().height(height)
            .drawWithCache {
                val line = Size.edge.toPx()
                val inset = Space.x1.toPx() + line
                val gap = Space.x1.toPx()
                val side = size.height - inset * 2
                val count = (((size.width - inset * 2 + gap) / (side + gap)).roundToInt()).coerceAtLeast(1)
                val block = androidx.compose.ui.geometry.Size((size.width - inset * 2 - gap * (count - 1)) / count, side)
                val corner = CornerRadius(Radius.md.toPx())
                val small = CornerRadius(corner.x - inset / 2)
                val trough = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, corner)) }
                val drops = Drops(count)
                val paint = BlockPaint(colors, block, CornerRadius(small.x.coerceAtMost(side * 0.3f)))
                onDrawBehind {
                    val clock = progress.clock
                    drops.update(progress.shown, clock)
                    drawPath(trough, colors.surface)
                    clipPath(trough) {
                        for (i in 0 until count) {
                            val hue = lerp(colors.outlineNear, colors.outlineFar, if (count > 1) i / (count - 1f) else 0f)
                            val at = Offset(inset + i * (block.width + gap), inset)
                            val light = if (reduced) 0f else lightOn(i, count, clock)
                            with(paint) { slot(at, i, hue, light, reduced, clock, count, progress.known) }
                            drops.fallen(i, clock)?.let { with(paint) { block(at, hue, light, if (reduced) 1f else it, if (reduced) it else 1f) } }
                        }
                    }
                    drawRoundRect(
                        colors.edge, Offset(line / 2, line / 2),
                        androidx.compose.ui.geometry.Size(size.width - line, size.height - line),
                        CornerRadius(corner.x - line / 2), Stroke(line),
                    )
                }
            },
    )
}

private const val SPOKEN_STEPS = 20

private class BlockPaint(val colors: LoftColors, val size: androidx.compose.ui.geometry.Size, val corner: CornerRadius) {
    /** An empty place. While the light passes, a block shows through it. */
    fun DrawScope.slot(at: Offset, place: Int, hue: Color, light: Float, reduced: Boolean, clock: Float, count: Int, known: Float) {
        drawRoundRect(colors.line, at, size, corner, alpha = EMPTY)
        // With Reduce motion one block at a time is lit, without anything travelling between them.
        val glow = if (reduced) (if ((clock * 2).toInt() % count == place) 0.6f else 0f) else light
        if (glow <= 0f) return
        val grow = if (reduced) 1f else 0.6f + 0.4f * glow
        val shown = androidx.compose.ui.geometry.Size(size.width * grow, size.height * grow)
        val from = Offset(at.x + (size.width - shown.width) / 2, at.y + (size.height - shown.height) / 2)
        drawRoundRect(hue, from, shown, corner, alpha = glow * (1f - known * (1f - FAINT)))
    }

    /** A solid block that falls from above the bar, gives a little when it lands, and is still. */
    fun DrawScope.block(at: Offset, hue: Color, light: Float, fallen: Float, alpha: Float) {
        val fall = (fallen / LANDS_AT).coerceAtMost(1f)
        val give = if (fallen > LANDS_AT) sin((fallen - LANDS_AT) / (1f - LANDS_AT) * PI.toFloat()) * GIVES else 0f
        val lower = -(1f - fall * fall) * size.height * 1.3f
        val high = size.height * (1f - give)
        val top = Offset(at.x, at.y + lower + size.height - high)
        val lip = Size.rim.toPx()
        val face = lerp(hue, Color.White, light * SHINES)
        drawRoundRect(lerp(hue, colors.shade, 0.4f), top, androidx.compose.ui.geometry.Size(size.width, high), corner, alpha = alpha)
        drawRoundRect(face, top, androidx.compose.ui.geometry.Size(size.width, high - lip), corner, alpha = alpha)
    }

    private companion object {
        const val EMPTY = 0.4f
        const val FAINT = 0.28f
        const val LANDS_AT = 0.62f
        const val GIVES = 0.14f
        const val SHINES = 0.42f
    }
}

/** Runs a bar on its own, for progress that is a plain number. */
@Composable
fun rememberBlockProgress(target: Float?): BlockProgress {
    val progress = remember { BlockProgress() }
    val goal by rememberUpdatedState(target)
    LaunchedEffect(progress) {
        var last = 0L
        while (true) withFrameNanos { now ->
            if (last != 0L) progress.step((now - last) / 1e9f, goal)
            last = now
        }
    }
    return progress
}
