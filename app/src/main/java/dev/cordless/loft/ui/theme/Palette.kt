package dev.cordless.loft.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.core.settings.GroundFill
import dev.cordless.loft.core.settings.LivingKind
import dev.cordless.loft.core.settings.ThemeRecipe
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * A colour by how light it looks (0 to 1), how strong it is and where it stands on the colour wheel. Equal
 * lightness looks equally light in every hue, which red, green and blue cannot promise. A colour no screen
 * can show gives up strength until one can.
 */
internal fun oklch(light: Float, strength: Float, hue: Float): Color {
    var most = strength
    linear(light, most, hue)?.let { return it }
    var least = 0f
    repeat(12) {
        val middle = (least + most) / 2
        if (linear(light, middle, hue) != null) least = middle else most = middle
    }
    return linear(light, least, hue) ?: Color(light, light, light)
}

private fun linear(l: Float, c: Float, h: Float): Color? {
    val turn = Math.toRadians(h.toDouble())
    val a = c * cos(turn).toFloat()
    val b = c * sin(turn).toFloat()
    val long = (l + 0.39633778f * a + 0.21580376f * b).pow3()
    val mid = (l - 0.10556135f * a - 0.06385417f * b).pow3()
    val short = (l - 0.08948418f * a - 1.2914856f * b).pow3()
    val red = 4.0767417f * long - 3.3077116f * mid + 0.23096994f * short
    val green = -1.268438f * long + 2.6097574f * mid - 0.34131938f * short
    val blue = -0.0041960863f * long - 0.7034186f * mid + 1.7076147f * short
    if (minOf(red, green, blue) < -SLACK || maxOf(red, green, blue) > 1f + SLACK) return null
    return Color(red.encoded(), green.encoded(), blue.encoded())
}

private const val SLACK = 0.0015f

private fun Float.pow3() = this * this * this

private fun Float.encoded(): Float {
    val v = coerceIn(0f, 1f)
    return if (v <= 0.0031308f) v * 12.92f else 1.055f * v.pow(1 / 2.4f) - 0.055f
}

internal fun contrastOf(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f
    val y = b.luminance() + 0.05f
    return if (x > y) x / y else y / x
}

/**
 * Starts at [light] and goes darker, or lighter with [up], until it stands out from all of [behind] by [least]. What
 * lives on the ground is only sometimes [under] a word, so there the minimum is enough.
 */
private fun readable(light: Float, strength: Float, hue: Float, up: Boolean, least: Float, behind: List<Color>, under: List<Color> = emptyList(), leastUnder: Float = minOf(least, MINIMUM)): Color {
    var l = light
    var color = oklch(l, strength, hue)
    while ((behind.any { contrastOf(color, it) < least } || under.any { contrastOf(color, it) < leastUnder }) && l in 0.02f..0.98f) {
        l += if (up) 0.01f else -0.01f
        color = oklch(l, strength, hue)
    }
    return color
}

/** A little more than what body text needs, for the rounding on the way to the screen. */
private const val MINIMUM = 4.6f

/** Every colour of a theme, worked out from what the player chose. */
fun paletteOf(recipe: ThemeRecipe): LoftColors {
    val r = recipe.clean()
    val tint = r.tint / ThemeRecipe.STEPS.toFloat()
    val strength = r.vivid / ThemeRecipe.STEPS.toFloat() * 0.22f
    val near = r.near.toFloat()
    val far = r.far.toFloat()

    /** White and black with a breath of the tint. [amount] says how much of it this role can take. */
    fun grey(light: Float, amount: Float = 1f): Color {
        val least = (if (r.dark) 0.012f else 0.005f) * if (r.isGrey) 0.5f else 1f
        val breath = (least + (if (r.dark) 0.055f else 0.05f) * tint) * amount
        // Without a colour the ink on tinted paper is still ink, not brown.
        return oklch(light, if (r.isGrey && !r.dark && light < 0.5f) breath.coerceAtMost(INK) else breath, r.tintHue.toFloat())
    }

    val shared = when {
        !r.isGrey -> Shared(
            solidNear = readable(0.56f, strength, near, up = false, 4.6f, listOf(Color.White)),
            solidFar = readable(0.54f, strength, far, up = false, 4.6f, listOf(Color.White)),
            onSolid = Color.White,
        )
        // Without a colour what is chosen is the strongest there is: graphite on white, and silver on black.
        r.dark -> Shared(grey(0.975f, 0.5f), grey(0.83f, 0.8f), grey(0.2f))
        else -> Shared(grey(0.4f, 2f), grey(0.27f, 2f), Color.White)
    }
    return if (r.dark) dark(r, ::grey, shared, near, far, strength) else light(r, ::grey, shared, near, far, strength)
}

/** The most colour dark ink may have in a theme without one. */
private const val INK = 0.01f

/** A fixed colour, a little deeper or paler where it would not stand out from all of [behind]. */
private fun Color.standing(up: Boolean, behind: List<Color>): Color {
    val end = if (up) Color.White else Color.Black
    return generateSequence(0f) { it + 0.04f }.takeWhile { it <= 1f }.map { lerp(this, end, it) }.firstOrNull { now -> behind.all { contrastOf(now, it) >= 3.1f } } ?: end
}

/** The two ends of the sky: a breath of grey, or the accent, soft or at full strength. */
private fun skyOf(r: ThemeRecipe, calm: Pair<Color, Color>, soft: Pair<Float, Float>, deep: Pair<Float, Float>, near: Float, far: Float, strength: Float): Pair<Color, Color> =
    when (r.fill) {
        GroundFill.Calm -> calm
        GroundFill.Fade -> oklch(soft.first, strength * 0.28f, near) to oklch(soft.second, strength * 0.42f, far)
        GroundFill.Deep -> oklch(deep.first, strength * 0.62f, near) to oklch(deep.second, strength * 0.72f, far)
    }

private class Shared(val solidNear: Color, val solidFar: Color, val onSolid: Color)

private fun light(r: ThemeRecipe, grey: (Float, Float) -> Color, shared: Shared, near: Float, far: Float, strength: Float): LoftColors {
    val (skyFar, skyNear) = skyOf(r, grey(0.975f, 0.8f) to grey(0.93f, 1f), 0.955f to 0.91f, 0.92f to 0.865f, near, far, strength)
    val base = grey(0.972f, 0.8f)
    val surface = grey(0.955f, 1f)
    val behind = listOf(skyFar, skyNear, base, surface)
    val dots = if (r.fill == GroundFill.Calm) grey(0.875f, 1.5f) else lerp(skyNear, Color.White, 0.5f)
    val livingNear = oklch(0.8f, strength * 0.56f, near)
    val livingFar = oklch(0.79f, strength * 0.56f, far)
    val lives = if (r.living == LivingKind.None) emptyList() else listOf(livingNear, livingFar)
    val ink = if (r.isGrey) 0.006f + 0.022f * r.tint / ThemeRecipe.STEPS else 0.028f
    fun words(from: Float) = readable(from, ink, r.tintHue.toFloat(), up = false, if (r.fill == GroundFill.Calm) 5.2f else 6.6f, behind, lives)
    return LoftColors(
        isLight = true,
        skyFar = skyFar, skyNear = skyNear, dots = dots,
        bgBase = base, bgRaised = Color.White, surface = surface, surfaceFocused = Color.White,
        rim = Color.White, shade = oklch(0.36f, if (r.isGrey) 0.012f else 0.05f, r.tintHue.toFloat()), line = grey(0.875f, 1.6f), edge = grey(0.9f, 1.4f),
        textPrimary = words(0.26f), textSecondary = words(0.43f), textMuted = words(0.49f),
        accent = shared.solidNear, accentLamp = Color(0xFFBF5B08).standing(false, behind + lives),
        focusRing = readable(if (r.isGrey) 0.32f else 0.56f, strength, near, up = false, 4.6f, behind + Color.White, lives, 3.1f),
        outlineNear = readable(if (r.isGrey) 0.26f else 0.66f, strength, near, up = false, 3.1f, behind, lives),
        outlineFar = readable(if (r.isGrey) 0.54f else 0.62f, strength, far, up = false, 3.1f, behind, lives),
        success = Color(0xFF16805A).standing(false, behind + lives), warning = Color(0xFFAD5E00).standing(false, behind + lives),
        danger = Color(0xFFC92D40).standing(false, behind + lives),
        scrim = Color(0xFF12141F),
        pieceTop = Color.White, pieceLow = grey(0.965f, 0.9f), trayTop = grey(0.985f, 0.6f), trayLow = grey(0.94f, 1f), glint = Color.White,
        solidNear = shared.solidNear, solidFar = shared.solidFar, onSolid = shared.onSolid, isGrey = r.isGrey, cardInk = grey(0.28f, 2f),
        plateTop = grey(0.37f, 4f), plateLow = grey(0.27f, 3f), chipTop = grey(0.37f, 4f), chipLow = grey(0.27f, 3f), chipInk = Color.White,
        livingNear = livingNear, livingFar = livingFar, lives = lives.isNotEmpty(),
        icons = r.icons, kind = r.surface, paleCards = r.hasPaleCards,
    )
}

private fun dark(r: ThemeRecipe, grey: (Float, Float) -> Color, shared: Shared, near: Float, far: Float, strength: Float): LoftColors {
    val raised = grey(0.275f, 1f)
    val focused = grey(0.35f, 1f)
    val (skyFar, skyNear) = skyOf(r, grey(0.14f, 0.8f) to grey(0.205f, 1f), 0.2f to 0.26f, 0.27f to 0.32f, near, far, strength)
    val behind = listOf(raised, focused, grey(0.3f, 1f), skyFar, skyNear)
    val dots = if (r.fill == GroundFill.Calm) grey(0.29f, 1.2f) else lerp(skyNear, Color.White, 0.13f)
    val livingNear = oklch(0.44f, strength * 0.56f, near)
    val livingFar = oklch(0.43f, strength * 0.56f, far)
    val lives = if (r.living == LivingKind.None) emptyList() else listOf(livingNear, livingFar)
    fun words(from: Float) = readable(from, 0.012f, r.tintHue.toFloat(), up = true, if (r.fill == GroundFill.Calm) 4.7f else 6.2f, behind, lives)
    return LoftColors(
        isLight = false,
        skyFar = skyFar, skyNear = skyNear, dots = dots,
        bgBase = grey(0.125f, 0.7f), bgRaised = raised, surface = grey(0.3f, 1f), surfaceFocused = focused,
        rim = grey(0.37f, 1f), shade = Color.Black, line = grey(0.42f, 1f), edge = grey(0.36f, 1f),
        textPrimary = words(0.975f), textSecondary = words(0.86f), textMuted = words(0.75f),
        accent = shared.solidNear, accentLamp = Color(0xFFFFCF7A).standing(true, behind + lives),
        focusRing = readable(if (r.isGrey) 0.96f else 0.79f, strength * 0.7f, near, up = true, 4.6f, behind, lives, 3.1f),
        outlineNear = readable(if (r.isGrey) 0.98f else 0.76f, strength, near, up = true, 3.1f, behind, lives),
        outlineFar = readable(0.7f, strength, far, up = true, 3.1f, behind, lives),
        success = Color(0xFF7FE0AE).standing(true, behind + lives), warning = Color(0xFFFFC46B).standing(true, behind + lives),
        danger = Color(0xFFFF9DA6).standing(true, behind + lives),
        scrim = Color.Black,
        pieceTop = grey(0.355f, 1f), pieceLow = grey(0.285f, 1f), trayTop = grey(0.245f, 1f), trayLow = grey(0.185f, 1f), glint = grey(0.56f, 1f),
        solidNear = shared.solidNear, solidFar = shared.solidFar, onSolid = shared.onSolid, isGrey = r.isGrey, cardInk = grey(0.27f, 1.4f),
        plateTop = grey(0.43f, 1.4f), plateLow = grey(0.32f, 1.4f), chipTop = Color.White, chipLow = grey(0.88f, 0.6f), chipInk = grey(0.27f, 1f),
        livingNear = livingNear, livingFar = livingFar, lives = lives.isNotEmpty(),
        icons = r.icons, kind = r.surface, paleCards = r.hasPaleCards,
    )
}
