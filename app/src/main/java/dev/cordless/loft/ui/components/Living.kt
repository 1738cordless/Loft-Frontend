package dev.cordless.loft.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as Argb
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.core.settings.LivingKind
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.ui.theme.Loft
import java.util.Random
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The background that lives behind everything. It has a layer of its own, so a step redraws nothing but itself,
 * and everything it draws with is made once for its size and colours.
 */
@Composable
internal fun Living(recipe: ThemeRecipe, isTop: Boolean, modifier: Modifier = Modifier) {
    val kind = recipe.livingOn(isTop)
    if (kind == LivingKind.None) return
    val colors = Loft.colors
    val seconds = groundSeconds(LocalDrift.current && !Loft.reduceMotion, recipe.pace)
    Box(
        modifier.fillMaxSize().graphicsLayer {}.drawWithCache {
            val look = LivingLook(size.width, size.height, colors.livingNear.toArgb(), colors.livingFar.toArgb(), recipe.presence / ThemeRecipe.STEPS.toFloat(), isTop)
            val painter = livingOf(kind, look)
            onDrawBehind { drawIntoCanvas { painter.draw(it.nativeCanvas, seconds()) } }
        },
    )
}

/** What a living background is made for. [presence] goes from 0 to 1. */
internal class LivingLook(val wide: Float, val high: Float, val near: Int, val far: Int, val presence: Float, val isTop: Boolean) {
    /** One hundredth of the shorter side, so a small picture of a screen shows the same as the screen. */
    val unit = minOf(wide, high) / 100f

    /** [full] is how solid something is at the strongest. Even the faintest can still be seen. */
    fun alpha(full: Float) = (255 * full * (0.3f + 0.7f * presence)).toInt().coerceIn(0, 255)
}

/**
 * Draws one moment of a living background. The moment is all it depends on, so two grounds on top of each other
 * are always the same picture. Nothing may be created in [draw].
 */
internal fun interface LivingPainter {
    fun draw(canvas: Canvas, seconds: Double)
}

internal fun livingOf(kind: LivingKind, look: LivingLook): LivingPainter = when (kind) {
    LivingKind.None -> LivingPainter { _, _ -> }
    LivingKind.Glow -> Glow(look)
    LivingKind.Waves -> Waves(look)
    LivingKind.Bubbles -> Bubbles(look)
    LivingKind.Confetti -> Confetti(look)
    LivingKind.Stars -> Stars(look)
    LivingKind.Beams -> Beams(look)
    LivingKind.Blocks -> Blocks(look)
    LivingKind.Rain -> Rain(look)
}

private const val TURN = 2 * PI

/** Where something is on a way that takes [round] seconds and starts over, from 0 to 1. */
internal fun along(seconds: Double, round: Float, start: Float): Float = ((seconds / round + start) % 1.0).toFloat()

/** Back and forth between -1 and 1 in [round] seconds. */
internal fun swing(seconds: Double, round: Float, start: Float): Float = sin(TURN * along(seconds, round, start)).toFloat()

private fun fresh() = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
private fun faded(color: Int, alpha: Int) = Argb.argb(alpha, Argb.red(color), Argb.green(color), Argb.blue(color))

/** The same numbers every time, so a background looks the same on every start. */
private class Chance(seed: Long) {
    private val random = Random(seed)
    fun between(from: Float, to: Float) = from + random.nextFloat() * (to - from)
    fun list(count: Int, from: Float, to: Float) = FloatArray(count) { between(from, to) }
}

/**
 * A light that fades out towards its edge, painted once into a small picture. Drawing that larger costs the graphics
 * chip one copy, where a gradient would be worked out again for every dot of the screen and every step.
 */
private fun lamp(wide: Int, high: Int, alphaAt: (x: Float, y: Float) -> Float, color: Int): Bitmap {
    val dots = IntArray(wide * high) { faded(color, (255 * alphaAt((it % wide + 0.5f) / wide * 2 - 1, (it / wide + 0.5f) / high * 2 - 1)).roundToInt().coerceIn(0, 255)) }
    return Bitmap.createBitmap(dots, wide, high, Bitmap.Config.ARGB_8888)
}

/** From 0 to 1 and as soft at both ends. */
internal fun soft(way: Float): Float = way.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

private fun copying() = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

/** Large soft lights that wander past each other. */
private class Glow(private val look: LivingLook) : LivingPainter {
    private fun light(color: Int) = (look.alpha(0.95f) / 255f).let { full -> lamp(LAMP, LAMP, { x, y -> full * soft(1f - hypot(x, y)) }, color) }

    private val lights = arrayOf(light(look.near), light(look.far))
    private val reach = maxOf(look.wide, look.high)
    private val paint = copying()
    private val to = RectF()

    override fun draw(canvas: Canvas, seconds: Double) {
        for (i in 0 until COUNT) {
            val x = look.wide * (0.5f + 0.5f * swing(seconds, 53f + 11f * i, i * 0.37f))
            val y = look.high * (0.5f + 0.52f * swing(seconds, 67f - 7f * i, i * 0.61f + 0.2f))
            val r = reach * (0.34f + 0.05f * (i % 3) + 0.03f * swing(seconds, 31f, i * 0.23f))
            to.set(x - r, y - r, x + r, y + r)
            canvas.drawBitmap(lights[i % 2], null, to, paint)
        }
    }

    private companion object {
        const val COUNT = 4
        const val LAMP = 128
    }
}

/** Hills of water, one behind the other. The front ones are faster, as they are from a boat. */
private class Waves(private val look: LivingLook) : LivingPainter {
    private val length = FloatArray(COUNT) { look.wide.coerceAtLeast(look.high * 1.3f) * (0.95f - 0.13f * it) }
    private val crest = look.high * 0.05f

    /** Long enough to slide by one whole wave without showing an end. */
    private fun outline(i: Int, closed: Boolean) = Path().apply {
        val wave = length[i]
        val high = crest * (1f - 0.1f * i)
        moveTo(-wave, 0f)
        val times = (look.wide / wave).toInt() + 2
        repeat(times) {
            rCubicTo(wave * 0.18f, 0f, wave * 0.32f, -high * 2, wave * 0.5f, -high * 2)
            rCubicTo(wave * 0.18f, 0f, wave * 0.32f, high * 2, wave * 0.5f, high * 2)
        }
        if (closed) {
            rLineTo(0f, look.high * 1.2f)
            lineTo(-wave, look.high * 1.2f)
            close()
        }
    }

    private val water = Array(COUNT) { outline(it, closed = true) }
    private val edges = Array(COUNT) { outline(it, closed = false) }
    private val fills = Array(COUNT) { fresh().apply { color = if (it % 2 == 0) look.far else look.near; alpha = look.alpha(0.26f + 0.1f * it) } }
    private val line = Array(COUNT) {
        fresh().apply { style = Paint.Style.STROKE; strokeWidth = look.unit * 0.34f; color = look.near; alpha = look.alpha(0.55f) }
    }

    override fun draw(canvas: Canvas, seconds: Double) {
        for (i in 0 until COUNT) {
            val x = length[i] * along(seconds, 46f - 7f * i, i * 0.31f) * if (i % 2 == 0) 1f else -1f
            val y = look.high * ((if (look.isTop) 0.6f else 0.36f) + (if (look.isTop) 0.13f else 0.2f) * i) + crest * 0.5f * swing(seconds, 17f + 3f * i, i * 0.27f)
            val saved = canvas.save()
            canvas.translate(if (x < 0f) x + length[i] else x, y)
            canvas.drawPath(water[i], fills[i])
            canvas.drawPath(edges[i], line[i])
            canvas.restoreToCount(saved)
        }
    }

    private companion object { const val COUNT = 4 }
}

/** Soft round bubbles that rise and sway. */
private class Bubbles(private val look: LivingLook) : LivingPainter {
    private val chance = Chance(11)
    private val left = FloatArray(COUNT) { (it * 0.618f + chance.between(-0.03f, 0.03f)).mod(1f) }
    private val start = chance.list(COUNT, 0f, 1f)
    private val radius = FloatArray(COUNT) { look.unit * if (it % 5 == 0) chance.between(13f, 19f) else if (it % 2 == 0) chance.between(5f, 9f) else chance.between(1.8f, 4f) }

    /** The middle is nearly clear and the rim holds the colour, like a real one. */
    private fun skin(color: Int): Bitmap {
        val middle = look.alpha(0.2f) / 255f
        val rim = look.alpha(0.9f) / 255f
        return lamp(SKIN, SKIN, { x, y ->
            val far = hypot(x, y)
            (middle + (rim - middle) * soft((far - 0.6f) / 0.34f)) * (1f - soft((far - 0.965f) / 0.03f))
        }, color)
    }

    private val skins = arrayOf(skin(look.near), skin(look.far))
    private val paint = copying()
    private val to = RectF()
    private val glint = fresh().apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = look.near
        alpha = look.alpha(0.9f)
    }

    override fun draw(canvas: Canvas, seconds: Double) {
        for (i in 0 until COUNT) {
            val r = radius[i]
            val round = 60f - 1.2f * r / look.unit
            val y = look.high + r - along(seconds, round, start[i]) * (look.high + r * 2)
            val x = look.wide * left[i] + look.unit * 3.5f * swing(seconds, 13f + i % 5, start[i])
            to.set(x - r, y - r, x + r, y + r)
            canvas.drawBitmap(skins[i % 2], null, to, paint)
            if (i % 2 != 0) continue
            glint.strokeWidth = r * 0.07f
            canvas.drawArc(x - r * 0.7f, y - r * 0.7f, x + r * 0.7f, y + r * 0.7f, 198f, 48f, false, glint)
        }
    }

    private companion object {
        const val COUNT = 20
        const val SKIN = 256
    }
}

/** What is on a controller, falling like paper: a cross, a round button, a long one and a box. */
private class Confetti(private val look: LivingLook) : LivingPainter {
    private val shapes = arrayOf(
        Path().apply {
            addRoundRect(-1f, -0.36f, 1f, 0.36f, 0.14f, 0.14f, Path.Direction.CW)
            op(Path().apply { addRoundRect(-0.36f, -1f, 0.36f, 1f, 0.14f, 0.14f, Path.Direction.CW) }, Path.Op.UNION)
        },
        Path().apply {
            addCircle(0f, 0f, 0.86f, Path.Direction.CW)
            addCircle(0f, 0f, 0.5f, Path.Direction.CCW)
        },
        Path().apply { addRoundRect(-1f, -0.32f, 1f, 0.32f, 0.32f, 0.32f, Path.Direction.CW) },
        Path().apply { addRoundRect(-0.78f, -0.78f, 0.78f, 0.78f, 0.3f, 0.3f, Path.Direction.CW) },
    )
    private val chance = Chance(5)
    private val left = FloatArray(COUNT) { (it * 0.618f + chance.between(-0.02f, 0.02f)).mod(1f) }
    private val start = chance.list(COUNT, 0f, 1f)
    private val side = FloatArray(COUNT) { look.unit * (1.7f + 1.5f * (it % 3)) }
    private val paints = Array(6) { fresh().apply { color = if (it % 2 == 0) look.near else look.far; alpha = look.alpha(0.5f + 0.2f * (it / 2)) } }

    override fun draw(canvas: Canvas, seconds: Double) {
        for (i in 0 until COUNT) {
            val s = side[i]
            val way = along(seconds, 52f - 9f * (i % 3), start[i])
            val saved = canvas.save()
            canvas.translate(look.wide * left[i] + look.unit * 4f * swing(seconds, 11f + i % 4, start[i]), way * (look.high + s * 3) - s * 1.5f)
            canvas.rotate(360f * along(seconds, 21f + 3f * (i % 5), start[i]) * if (i % 2 == 0) 1f else -1f)
            canvas.scale(s, s)
            canvas.drawPath(shapes[i % shapes.size], paints[i % 3 * 2 + i / 3 % 2])
            canvas.restoreToCount(saved)
        }
    }

    private companion object { const val COUNT = 30 }
}

/** Square stars in three depths. The near ones pass faster, and a few of them shine. */
private class Stars(private val look: LivingLook) : LivingPainter {
    private val chance = Chance(23)

    /** The field as x and y in turn, twice side by side, so it can slide by a whole screen. */
    private fun field(count: Int) = FloatArray(count * 4).also { dots ->
        for (i in 0 until count) {
            val x = look.wide * (i + chance.between(0.05f, 0.95f)) / count
            val y = look.high * (i * 0.618f + chance.between(-0.12f, 0.12f)).mod(1f)
            dots[i * 2] = x
            dots[i * 2 + 1] = y
            dots[(count + i) * 2] = x + look.wide
            dots[(count + i) * 2 + 1] = y
        }
    }

    private val fields = arrayOf(field((90 * look.spread).toInt()), field((44 * look.spread).toInt()), field((16 * look.spread).toInt()))
    private val paints = Array(3) {
        Paint().apply {
            strokeCap = Paint.Cap.SQUARE
            strokeWidth = look.unit * (0.45f + 0.35f * it)
            color = if (it == 1) look.far else look.near
            alpha = look.alpha(0.62f + 0.19f * it)
        }
    }
    private val shine = Paint().apply { color = look.near }
    private val sparkLeft = chance.list(SPARKS, 0.02f, 0.98f)
    private val sparkTop = chance.list(SPARKS, 0.05f, 0.95f)

    override fun draw(canvas: Canvas, seconds: Double) {
        for (i in 0..2) {
            val saved = canvas.save()
            canvas.translate(-look.wide * along(seconds, 520f - 170f * i, 0f), 0f)
            canvas.drawPoints(fields[i], paints[i])
            canvas.restoreToCount(saved)
        }
        // A spark is a small cross of pixels that opens and closes.
        val p = look.unit * 0.55f
        for (i in 0 until SPARKS) {
            val light = swing(seconds, 7f + i % 4 * 1.6f, sparkTop[i])
            if (light <= 0f) continue
            shine.alpha = (look.alpha(1f) * light).toInt()
            val x = (look.wide * (sparkLeft[i] + 1f - along(seconds, 180f, 0f))).mod(look.wide)
            val y = look.high * sparkTop[i]
            val arm = p * (1.2f + 2.6f * light)
            canvas.drawRect(x - p / 2, y - arm, x + p / 2, y + arm, shine)
            canvas.drawRect(x - arm, y - p / 2, x + arm, y + p / 2, shine)
        }
    }

    private companion object { const val SPARKS = 9 }
}

/** How much wider than a square the screen is, for things that are strewn over it. */
private val LivingLook.spread get() = (wide / high).coerceIn(0.8f, 2.2f)

/** Wide beams of light that lean like everything in Loft and sway across each other. */
private class Beams(private val look: LivingLook) : LivingPainter {
    private fun beam(color: Int) = (look.alpha(0.8f) / 255f).let { full ->
        lamp(ACROSS, 2, { x, _ -> full * soft((x + 1f) / 0.5f) * soft((1f - x) / 0.45f) }, color)
    }

    private val beams = arrayOf(beam(look.near), beam(look.far))
    private val paint = copying()
    private val to = RectF()

    override fun draw(canvas: Canvas, seconds: Double) {
        for (i in 0 until COUNT) {
            val x = look.wide * ((i + 0.5f) / COUNT + 0.13f * swing(seconds, 37f + 6f * i, i * 0.41f))
            val half = look.wide * (0.065f + 0.0225f * (i % 3))
            val saved = canvas.save()
            canvas.translate(x, look.high / 2)
            canvas.skew(LEANING + 0.05f * swing(seconds, 43f + 5f * i, i * 0.29f), 0f)
            to.set(-half, -look.high / 2, half, look.high / 2)
            canvas.drawBitmap(beams[i % 2], null, to, paint)
            canvas.restoreToCount(saved)
        }
    }

    private companion object {
        const val COUNT = 6
        const val ACROSS = 128
        const val LEANING = -0.36f
    }
}

/** Loft's own box in many sizes, tumbling upwards. */
private class Blocks(private val look: LivingLook) : LivingPainter {
    private val chance = Chance(31)
    private val left = FloatArray(COUNT) { (it * 0.7549f + 0.1f).mod(1f) }
    private val start = FloatArray(COUNT) { (it * 0.5698f + chance.between(-0.03f, 0.03f)).mod(1f) }
    private val side = FloatArray(COUNT) { look.unit * floatArrayOf(13f, 6f, 20f, 9f, 4f)[it % 5] }
    private val faces = Array(2) { fresh().apply { color = if (it == 0) look.near else look.far; alpha = look.alpha(0.4f) } }
    private val frames = Array(2) {
        fresh().apply { style = Paint.Style.STROKE; strokeWidth = 0.14f; color = if (it == 0) look.near else look.far; alpha = look.alpha(0.95f) }
    }

    override fun draw(canvas: Canvas, seconds: Double) {
        for (i in 0 until COUNT) {
            val s = side[i]
            val y = look.high + s * 1.5f - along(seconds, 84f - 1.6f * s / look.unit, start[i]) * (look.high + s * 3)
            val saved = canvas.save()
            canvas.translate(look.wide * left[i] + look.unit * 3f * swing(seconds, 29f + i % 3, start[i]), y)
            canvas.rotate(360f * along(seconds, 58f + 7f * (i % 4), start[i]) * if (i % 2 == 0) 1f else -1f)
            canvas.scale(s, s)
            canvas.drawRoundRect(-1f, -1f, 1f, 1f, 0.46f, 0.46f, faces[i % 2])
            canvas.drawRoundRect(-0.93f, -0.93f, 0.93f, 0.93f, 0.39f, 0.39f, frames[i % 2])
            canvas.restoreToCount(saved)
        }
    }

    private companion object { const val COUNT = 15 }
}

/** Fine slanted lines in three depths, each depth one call for the graphics chip. */
private class Rain(private val look: LivingLook) : LivingPainter {
    private val chance = Chance(41)
    private val counts = IntArray(3) { ((46 - 12 * it) * look.spread).toInt() }
    private val left = Array(3) { layer -> FloatArray(counts[layer]) { (it + chance.between(0f, 1f)) / counts[layer] } }
    private val start = Array(3) { layer -> chance.list(counts[layer], 0f, 1f) }
    private val lines = Array(3) { FloatArray(counts[it] * 4) }
    private val paints = Array(3) {
        fresh().apply {
            strokeCap = Paint.Cap.ROUND
            strokeWidth = look.unit * (0.22f + 0.13f * it)
            color = if (it == 1) look.far else look.near
            alpha = look.alpha(0.6f + 0.18f * it)
        }
    }

    override fun draw(canvas: Canvas, seconds: Double) {
        for (layer in 0..2) {
            val long = look.unit * (5f + 4f * layer)
            val line = lines[layer]
            for (i in 0 until counts[layer]) {
                val y = along(seconds, 15f - 3.2f * layer + i % 4, start[layer][i]) * (look.high + long * 2) - long
                val x = look.wide * 1.25f * left[layer][i] - y * SLANT
                line[i * 4] = x
                line[i * 4 + 1] = y
                line[i * 4 + 2] = x + long * SLANT
                line[i * 4 + 3] = y - long
            }
            canvas.drawLines(line, paints[layer])
        }
    }

    private companion object { const val SLANT = 0.25f }
}
