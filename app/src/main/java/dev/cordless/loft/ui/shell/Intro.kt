package dev.cordless.loft.ui.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.feedback.SoundCue
import dev.cordless.loft.core.settings.GroundPattern
import dev.cordless.loft.ui.components.Print
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The opening: four letters drop in, a bar shoots across and clicks them together, and both screens open along
 * the slanted line that runs through all of Loft. One clock for both displays, so they always agree.
 */
@Stable
class Intro {
    /** Seconds since the first letter let go. */
    var time by mutableFloatStateOf(0f)
        private set
    var isOver by mutableStateOf(false)
        private set
    private val clock = Mutex()

    fun cancel() {
        isOver = true
    }

    /** Any press goes straight to the opening. */
    fun skip() {
        time = maxOf(time, IntroPlan.OPENS)
    }

    /** Both displays call this. The first one keeps the time, and the other takes over when it goes away. */
    suspend fun run(reduced: Boolean, isReady: () -> Boolean, play: (SoundCue, Float) -> Unit) = clock.withLock {
        var before = withFrameNanos { it }
        var waited = 0f
        while (!isOver) {
            withFrameNanos { now ->
                // The app is still starting up. A slow frame makes this wait instead of skipping a letter.
                val step = ((now - before) / 1e9f).coerceAtMost(IntroPlan.LONGEST_FRAME)
                before = now
                if (time == 0f && waited < IntroPlan.PATIENCE && !isReady()) {
                    waited += step
                    return@withFrameNanos
                }
                val last = time
                time = last + step
                if (!reduced) for ((at, cue, pitch) in IntroPlan.hits) if (last < at && time >= at) play(cue, pitch)
                if (time >= IntroPlan.ENDS) isOver = true
            }
        }
    }
}

/** When everything happens, in seconds, and how far each part has come at any moment. */
internal object IntroPlan {
    /** When each letter reaches the ground. */
    val lands = floatArrayOf(0.34f, 0.55f, 0.76f, 0.97f)
    private const val FALL = 0.27f

    /** Nothing but the ground can be seen until then. */
    const val STARTS = 0.06f
    private const val SHOOTS = 1.16f
    const val CLICKS = 1.32f

    /** From here on the word does not move any more until the screens open. */
    const val STANDS = 1.62f
    const val OPENS = 1.86f
    const val ENDS = 2.28f
    const val LONGEST_FRAME = 0.034f

    /** How long the first letter waits for the sounds to be read. */
    const val PATIENCE = 0.4f

    val hits = listOf(
        Triple(lands[0], SoundCue.Knock, 1f), Triple(lands[1], SoundCue.Knock, 1.122f), Triple(lands[2], SoundCue.Knock, 1.26f),
        Triple(lands[3], SoundCue.Knock, 1.498f), Triple(CLICKS, SoundCue.Click, 1f),
    )

    /** 0 high above and 1 on the ground. It falls like a thing with weight, faster and faster. */
    fun fallen(letter: Int, time: Float): Float = ((time - lands[letter]) / FALL + 1f).coerceIn(0f, 1f).let { it * it }

    /** How much a letter is pressed flat after landing, dying away as it settles. */
    fun squash(letter: Int, time: Float): Float {
        val since = time - lands[letter]
        return if (since <= 0f) 0f else 0.17f * exp(-9.5f * since) * cos(24f * since)
    }

    /** The letters already standing jump a little when the next one lands beside them. */
    fun hop(letter: Int, time: Float): Float {
        val hit = lands.withIndex().filter { it.index > letter && time >= it.value }.maxByOrNull { it.value } ?: return 0f
        val since = (time - hit.value) / 0.17f
        return if (since >= 1f) 0f else sin(since * PI.toFloat()) / (hit.index - letter)
    }

    /** The bar on its way from the left edge to its place. */
    fun bar(time: Float): Float = ((time - SHOOTS) / (CLICKS - SHOOTS)).coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) }

    /** 0 while the letters stand apart and 1 once the bar has pulled them together, with a little too much in between. */
    fun joined(time: Float): Float {
        val since = time - CLICKS
        return if (since <= 0f) 0f else 1f - exp(-14f * since) * cos(26f * since)
    }

    /** The light of the click, gone after a moment. */
    fun flash(time: Float): Float = if (time < CLICKS) 0f else exp(-7f * (time - CLICKS))

    /** The two halves of the screen: 0 closed and 1 out of sight. */
    fun opened(time: Float): Float = ((time - OPENS) / (ENDS - OPENS)).coerceIn(0f, 1f).let { it * it * (1.6f - 0.6f * it) }

    /** The light that a landing letter throws through the hinge onto the lower screen. */
    fun echo(letter: Int, time: Float): Float {
        val since = time - lands[letter]
        return if (since < 0f) 0f else exp(-6f * since)
    }
}

/** Covers one display while the intro plays. [hingeBelow] is true on the display with the letters. */
@Composable
internal fun IntroCover(intro: Intro, hingeBelow: Boolean, isReady: () -> Boolean, play: (SoundCue, Float) -> Unit) {
    val reduced = Loft.reduceMotion
    val colors = Loft.colors
    val mark = remember { IntroMark() }
    LaunchedEffect(intro) { intro.run(reduced, isReady, play) }
    Canvas(Modifier.fillMaxSize().onTap { intro.skip() }) {
        val time = intro.time
        // The ground of the intro is black in every theme, so without a colour its light is silver.
        val near = if (colors.isGrey) SILVER else colors.solidNear
        val far = if (colors.isGrey) Color.White else colors.solidFar
        if (reduced) {
            val gone = 1f - Motion.Decelerate.transform(((time - IntroPlan.OPENS) / 0.2f).coerceIn(0f, 1f))
            drawRect(INTRO_GROUND, alpha = gone)
            if (hingeBelow) with(mark) { still((time / 0.3f).coerceIn(0f, 1f) * gone) }
            return@Canvas
        }
        val open = IntroPlan.opened(time)
        if (open <= 0f) scene(mark, time, hingeBelow, near, far) else opening(mark, time, open, hingeBelow, near, far)
    }
}

private fun DrawScope.opening(mark: IntroMark, time: Float, open: Float, hingeBelow: Boolean, near: Color, far: Color) {
    // Two halves of the same picture, cut along the slanted line and drawn apart at a right angle to it.
    val lean = size.height * LEAN
    val top = Offset(size.width / 2 + lean / 2, 0f)
    val low = Offset(size.width / 2 - lean / 2, size.height)
    val along = low - top
    val away = Offset(along.y, -along.x) / along.getDistance() * (size.width * 0.72f * open)
    val fill = Brush.linearGradient(listOf(near, far), low, top)
    for (side in intArrayOf(-1, 1)) {
        val edge = if (side < 0) -size.width * 2 else size.width * 3
        val half = Path().apply {
            // It runs on far above and below the screen, so no edge of it comes into sight as it moves.
            val from = top - along * 0.6f
            val to = low + along * 0.6f
            moveTo(from.x, from.y); lineTo(to.x, to.y); lineTo(edge, to.y); lineTo(edge, from.y); close()
        }
        translate(away.x * side, away.y * side) {
            clipPath(half) { scene(mark, time, hingeBelow, near, far) }
            val beyond = along * 0.6f
            val thick = LINE.toPx()
            val gap = away / away.getDistance() * (thick * 1.1f * side)
            drawLine(fill, top - beyond - gap * -0.45f, low + beyond - gap * -0.45f, thick)
            drawLine(fill, top - beyond + gap * 2.1f * 0.9f, low + beyond + gap * 2.1f * 0.9f, thick * 0.3f)
        }
    }
}

private val SILVER = Color(0xFF9DA1AB)
private val INTRO_GROUND = Color(0xFF16181C)
private const val LEAN = 0.36f
private val LINE = 7.dp

private fun DrawScope.scene(mark: IntroMark, time: Float, hingeBelow: Boolean, near: Color, far: Color) {
    val corner = Offset(-size.width, -size.height)
    val whole = size * 3f
    // One piece hides everything below, so the graphics chip leaves it out and would have to draw all of it at once
    // when the screens open. In two pieces it is drawn: before the first letter, and while the whole word stands still.
    if (time < IntroPlan.STARTS || time in IntroPlan.STANDS..IntroPlan.OPENS) {
        val half = DrawSize(whole.width / 2, whole.height)
        drawRect(INTRO_GROUND, corner, half)
        // They overlap a little, so there is no seam.
        drawRect(INTRO_GROUND, corner + Offset(half.width - 2f, 0f), half)
    } else drawRect(INTRO_GROUND, corner, whole)
    with(Print) { printOf(GroundPattern.Dots, Color.White.copy(alpha = 0.07f)) }?.let { drawRect(it, corner, whole) }
    if (hingeBelow) return with(mark) { drop(time, near, far) }
    // Every landing can be seen on the lower screen as a light that runs along the hinge.
    val wide = mark.widthOn(size.width)
    val left = (size.width - wide) / 2
    IntroPlan.lands.indices.forEach { letter ->
        val light = IntroPlan.echo(letter, time)
        if (light > 0.02f) glow(left + wide * mark.middleOf(letter), size.width * (0.1f + 0.22f * (1f - light)), light, lerp(near, far, letter / 3f))
    }
    val flash = IntroPlan.flash(time)
    if (flash > 0.02f) glow(size.width / 2, size.width * (0.5f + 0.5f * (1f - flash)), flash, lerp(near, far, 0.5f))
}

private fun DrawScope.glow(x: Float, reach: Float, strength: Float, color: Color) {
    val high = reach * 0.7f
    scale(1f, high / reach, Offset(x, 0f)) {
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.7f * strength), color.copy(alpha = 0f)), Offset(x, 0f), reach), reach, Offset(x, 0f))
    }
    drawRect(
        Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = strength), Color.Transparent), x - reach, x + reach),
        Offset(x - reach, 0f), DrawSize(reach * 2, 3.dp.toPx()),
    )
}

/** The wordmark in the parts it is put together from: the same strokes as drawable/loft_wordmark. */
private class IntroMark {
    private val letters = listOf(
        "M58,46 L58,196",
        "M101,152 a45,45 0 1,0 90,0 a45,45 0 1,0 -90,0",
        "M260,196 L260,84 A36,36 0 0,1 296,48 L298,48",
        "M346,66 L346,158 A38,38 0 0,0 384,196 L388,196",
    ).map { PathParser().parsePathString(it).toPath() }
    private val middles = floatArrayOf(58f, 146f, 270f, 362f)
    private val stroke = Stroke(38f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    fun widthOn(screen: Float) = screen * 0.46f

    /** Where a letter stands, as a share of the width of the word. */
    fun middleOf(letter: Int) = (middles[letter] - LEFT) / WIDE

    private fun DrawScope.placed(draw: DrawScope.() -> Unit) {
        val grow = minOf(widthOn(size.width) / WIDE, size.height * 0.5f / HIGH)
        withTransform({
            translate((size.width - WIDE * grow) / 2 - LEFT * grow, (size.height - HIGH * grow) / 2 - TOP * grow)
            scale(grow, grow, Offset.Zero)
        }, draw)
    }

    /** All of it at once, for Reduce motion. */
    fun DrawScope.still(alpha: Float) = placed {
        letters.forEach { drawPath(it, Color.White, alpha, stroke) }
        drawLine(Color.White, Offset(BAR_FROM, BAR_Y), Offset(BAR_TO, BAR_Y), 38f, StrokeCap.Round, alpha = alpha)
    }

    fun DrawScope.drop(time: Float, near: Color, far: Color) {
        val room = size
        placed {
            val grow = minOf(widthOn(room.width) / WIDE, room.height * 0.5f / HIGH)
            val above = room.height / grow * 0.5f + HIGH
            val apart = 1f - IntroPlan.joined(time)
            letters.forEachIndexed { i, letter ->
                val fallen = IntroPlan.fallen(i, time)
                if (fallen <= 0f) return@forEachIndexed
                val flat = IntroPlan.squash(i, time)
                val x = (middles[i] - CENTRE) * 0.075f * apart
                val y = -(1f - fallen) * above - IntroPlan.hop(i, time) * 13f
                withTransform({
                    translate(x, y)
                    // Falling stretches it a little, landing presses it flat against the ground it stands on.
                    val speed = if (fallen < 1f) 0.07f * fallen else 0f
                    scale(1f + flat * 0.7f - speed * 0.5f, 1f - flat + speed, Offset(middles[i], GROUND))
                }) { drawPath(letter, Color.White, style = stroke) }
            }
            val bar = IntroPlan.bar(time)
            if (bar <= 0f) return@placed
            val start = -room.width / grow
            val head = start + (BAR_TO - start) * bar
            val tail = if (bar < 1f) head - (BAR_TO - BAR_FROM) * (1f + 2.4f * (1f - bar)) else BAR_FROM
            val lit = IntroPlan.flash(time)
            // It arrives in the colours of the theme and turns white as it clicks into place.
            val from = lerp(Color.White, near, lit)
            val to = lerp(Color.White, far, lit)
            drawLine(Brush.horizontalGradient(listOf(if (bar < 1f) near else from, if (bar < 1f) far else to), tail, head), Offset(tail, BAR_Y), Offset(head, BAR_Y), 38f, StrokeCap.Round)
        }
    }

    private companion object {
        const val LEFT = 39f
        const val TOP = 24f
        const val WIDE = 372f
        const val HIGH = 195f
        const val GROUND = 215f
        const val CENTRE = 225f
        const val BAR_Y = 116f
        const val BAR_FROM = 214f
        const val BAR_TO = 392f
    }
}
