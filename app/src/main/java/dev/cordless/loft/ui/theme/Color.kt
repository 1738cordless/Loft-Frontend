package dev.cordless.loft.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.core.settings.IconKind
import dev.cordless.loft.core.settings.KuroRecipe
import dev.cordless.loft.core.settings.ShiroRecipe
import dev.cordless.loft.core.settings.SurfaceKind
import dev.cordless.loft.ui.components.get

/** Colour roles. Screens name a role, never a value, so a theme can swap the whole set. */
@Immutable
data class LoftColors(
    val isLight: Boolean,
    /** The sky behind everything: far from the hinge, and close to it. */
    val skyFar: Color,
    val skyNear: Color,
    /** The fine dots over it, like the weave of a cushion. */
    val dots: Color,
    val bgBase: Color,
    val bgRaised: Color,
    val surface: Color,
    val surfaceFocused: Color,
    /** The pale edge around every tile, and the shade it casts. */
    val rim: Color,
    val shade: Color,
    val line: Color,
    /** The thin line around tiles, panels and bars that gives each of them a clean edge. */
    val edge: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    /** A strong fill that always carries white words. */
    val accent: Color,
    val accentLamp: Color,
    val focusRing: Color,
    /** The two ends of the outline. It is the same everywhere, so the eye always knows it. */
    val outlineNear: Color,
    val outlineFar: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val scrim: Color,
    /** A raised piece from its lit upper edge to its lower one, and the tray that pieces lie in. */
    val pieceTop: Color,
    val pieceLow: Color,
    val trayTop: Color,
    val trayLow: Color,
    /** Light caught by an upper edge. */
    val glint: Color,
    /** The accent as a fill that carries white words, from its one end to the other: what is chosen or switched on. */
    val solidNear: Color,
    val solidFar: Color,
    /** A block that carries white words when marks are black and white. */
    val plateTop: Color,
    val plateLow: Color,
    /** The small plate an icon stands on then, and the icon itself. */
    val chipTop: Color,
    val chipLow: Color,
    val chipInk: Color,
    /** What a living background is drawn with. Words can be read on both, so they can on everything between them and the sky. */
    val livingNear: Color,
    val livingFar: Color,
    /** True when something lives on the ground, so what has to stand out from it needs more of its colour. */
    val lives: Boolean,
    val icons: IconKind,
    val kind: SurfaceKind,
    val paleCards: Boolean,
) {
    /** Empty grid cells sit directly on the sky, not on an opaque surface. */
    val gridOutline get() = if (isLight) lerp(line, textSecondary, 0.24f) else line

    /** A colour of the library made strong enough for a mark or a line: deepened on white, lifted on black. */
    fun ringFor(hue: Color?): Color = when {
        hue == null -> focusRing
        hue == danger -> danger
        icons != IconKind.Colour -> focusRing
        isLight -> lerp(hue, Color.Black, if (lives) 0.34f else 0.17f)
        else -> lerp(hue, Color.White, if (lives) 0.4f else 0.3f)
    }

    /** A block of [hue], or of what this theme uses in its place, from its lit corner to its deep one. With [words] white ones can be read on it. */
    fun plateOf(hue: Color, words: Boolean = true): Pair<Color, Color> = when {
        hue == danger -> hue.wordGlaze(!isLight)
        icons == IconKind.Mono -> plateTop to plateLow
        icons == IconKind.Accent || hue == accent -> solidNear to solidFar
        words -> hue.wordGlaze(!isLight)
        else -> hue.asPlate().glaze(!isLight)
    }

    /** The small plate of one icon, and the colour of the icon on it. */
    fun chipOf(hue: Color): Triple<Color, Color, Color> {
        if (icons == IconKind.Mono && hue != danger) return Triple(chipTop, chipLow, chipInk)
        val (bright, low) = plateOf(hue, words = false)
        // The shine may be as bright as it likes above the icon, but not behind it.
        var top = bright
        repeat(12) { if (lerp(top, low, ICON_STARTS).luminance() > ICON_READS_BELOW) top = lerp(top, low, 0.16f) }
        return Triple(top, low, Color.White)
    }

    /** What is chosen or switched on. It is the accent everywhere, unless everything has a colour of its own. */
    fun solidOf(hue: Color): Pair<Color, Color> = when {
        hue == danger -> hue.wordGlaze()
        icons == IconKind.Colour && hue != accent -> hue.wordGlaze()
        else -> solidNear to solidFar
    }

    /** The same roles for anything printed on a coloured tile. */
    fun onFace() = copy(
        textPrimary = Color.White, textSecondary = Color.White, textMuted = Color.White,
        line = Color.White.copy(alpha = 0.3f), surface = Color.White.copy(alpha = 0.18f),
        focusRing = Color.White, accentLamp = Color(0xFFFFE08A), success = Color.White, warning = Color.White, danger = Color.White,
    )
}

/** Shiro, white, and Kuro, black: the two themes Loft comes with. */
val ShiroColors = paletteOf(ShiroRecipe)
val KuroColors = paletteOf(KuroRecipe)

/**
 * Eight clear colours for icon plates, covers and the outline. They carry white icons, never words:
 * words always stand on white or black, where they are easiest to read.
 */
val SystemHues = listOf(
    Color(0xFF3E86FA), Color(0xFFF0524B), Color(0xFF1FA268), Color(0xFF8A63F2),
    Color(0xFFEB6A1C), Color(0xFF129DB3), Color(0xFFEA4C92), Color(0xFF6C74A0),
)

private const val ICON_READS_BELOW = 0.3f
private const val COLOURLESS = 0.14f
private const val WORDS_READ_BELOW = 0.183f

/** An icon's own colour made clear enough for an outline, or null when it hardly has one. */
fun Color.asAccent(): Color? {
    val most = maxOf(red, green, blue)
    val least = minOf(red, green, blue)
    if (most == 0f || (most - least) / most < COLOURLESS) return null
    // Stretch the distance between the strongest and weakest part, keeping the hue between them.
    fun clear(part: Float) = 0.12f + 0.78f * (part - least) / (most - least)
    return Color(clear(red), clear(green), clear(blue)).asPlate()
}

/** Darkens any colour just enough for a white icon, or an outline on white, to stand out. */
fun Color.asPlate(): Color {
    var face = copy(alpha = 1f)
    while (face.luminance() > ICON_READS_BELOW) face = lerp(face, Color.Black, 0.06f)
    return face
}

/** Deep enough to carry small white words: for a box that is switched on and keeps its name on its colour. */
fun Color.asSolid(): Color {
    if (luminance() <= WORDS_READ_BELOW) return copy(alpha = 1f)
    // Darkened with black, orange turns to mud. A ripe colour gets deeper and redder instead.
    val (hue, rich, bright) = hsv()
    val ripe = if (hue in WARM) hue - (hue - WARM.start) * 0.5f else hue
    val full = if (rich < GREYISH) rich else (rich * 1.15f).coerceAtMost(1f)
    var value = bright
    var face = Color.hsv(ripe, full, value)
    while (face.luminance() > WORDS_READ_BELOW) {
        value -= 0.02f
        face = Color.hsv(ripe, full, value)
    }
    return face
}

private val WARM = 12f..64f
private const val GREYISH = 0.35f

/** Hue from 0 to 360, then how rich and how bright it is from 0 to 1. A grey counts as blue. */
private fun Color.hsv(): Triple<Float, Float, Float> {
    val bright = maxOf(red, green, blue)
    val spread = bright - minOf(red, green, blue)
    val hue = when {
        spread == 0f -> BLUE
        bright == red -> 60f * (((green - blue) / spread + 6f) % 6f)
        bright == green -> 60f * ((blue - red) / spread + 2f)
        else -> 60f * ((red - green) / spread + 4f)
    }
    return Triple(hue % 360f, if (bright == 0f) 0f else spread / bright, bright)
}

/**
 * A colour as a glaze over porcelain: where light falls it is paler and warmer, and it runs down into a
 * deeper shade that leans towards blue, as real shadows do. [dim] is for when the lights are out.
 */
fun Color.glaze(dim: Boolean = false): Pair<Color, Color> {
    val (hue, rich, bright) = hsv()
    val away = ((BLUE - hue + 540f) % 360f) - 180f
    val turn = if (away >= 0f) 1f else -1f
    fun shade(shift: Float, s: Float, v: Float) = Color.hsv((hue + turn * shift + 360f) % 360f, (rich * s).coerceIn(0f, 1f), (bright * v).coerceIn(0f, 1f))
    return if (dim) shade(-7f, 0.84f, 1.04f) to shade(7f, 1.08f, 0.76f) else shade(-8f, 0.72f, 1.12f) to shade(8f, 1.1f, 0.88f)
}

private const val BLUE = 236f

/** How far down its plate an icon begins: it takes up a little over half of it. */
internal const val ICON_STARTS = 0.22f

/** The same glaze, deep enough all the way up to carry white words. */
fun Color.wordGlaze(dim: Boolean = false): Pair<Color, Color> {
    val solid = asSolid()
    val (top, low) = solid.glaze(dim)
    // The light only takes it as far as words allow.
    return lerp(solid, top, 0.4f).asSolid() to lerp(solid, low, 0.6f)
}
