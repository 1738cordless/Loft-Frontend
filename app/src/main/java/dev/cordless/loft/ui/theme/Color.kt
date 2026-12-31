package dev.cordless.loft.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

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
) {
    /** Empty grid cells sit directly on the sky, not on an opaque surface. */
    val gridOutline get() = if (isLight) lerp(line, textSecondary, 0.24f) else line

    /** A colour of the library made strong enough for a mark or a line: deepened on white, lifted on black. */
    fun ringFor(hue: Color?): Color = when {
        hue == null -> focusRing
        isLight -> lerp(hue, Color.Black, 0.14f)
        else -> lerp(hue, Color.White, 0.3f)
    }

    /** The same roles for anything printed on a coloured tile. */
    fun onFace() = copy(
        textPrimary = Color.White, textSecondary = Color.White, textMuted = Color.White,
        line = Color.White.copy(alpha = 0.3f), surface = Color.White.copy(alpha = 0.18f),
        focusRing = Color.White, accentLamp = Color(0xFFFFE08A), success = Color.White, warning = Color.White, danger = Color.White,
    )
}

/** Shiro, white: pearl, white rims and soft shade. */
val ShiroColors = LoftColors(
    isLight = true,
    skyFar = Color(0xFFF1F3F9),
    skyNear = Color(0xFFE3E6F0),
    dots = Color(0xFFC9CEE0),
    bgBase = Color(0xFFF5F6FA),
    bgRaised = Color(0xFFFFFFFF),
    surface = Color(0xFFF0F1F7),
    surfaceFocused = Color(0xFFFFFFFF),
    rim = Color(0xFFFFFFFF),
    shade = Color(0xFF3F4872),
    line = Color(0xFFD3D6E4),
    edge = Color(0xFFDADDE9),
    textPrimary = Color(0xFF2A2D3E),
    textSecondary = Color(0xFF4E5369),
    textMuted = Color(0xFF555A71),
    accent = Color(0xFF3B78EE),
    accentLamp = Color(0xFFBF5B08),
    focusRing = Color(0xFF2B6FE3),
    outlineNear = Color(0xFF0A84CB),
    outlineFar = Color(0xFF8A4DF5),
    success = Color(0xFF16805A),
    warning = Color(0xFFAD5E00),
    danger = Color(0xFFCB2F42),
    scrim = Color(0xFF10183A),
    pieceTop = Color(0xFFFFFFFF),
    pieceLow = Color(0xFFEDEFF7),
    trayTop = Color(0xFFFAFBFE),
    trayLow = Color(0xFFE4E7F1),
    glint = Color(0xFFFFFFFF),
)

/** Kuro, black: the same cushions with the lights out, dark enough for screens that switch black pixels off. */
val KuroColors = LoftColors(
    isLight = false,
    skyFar = Color(0xFF090A10),
    skyNear = Color(0xFF141723),
    dots = Color(0xFF242A3C),
    bgBase = Color(0xFF07080C),
    bgRaised = Color(0xFF222633),
    surface = Color(0xFF282C3A),
    surfaceFocused = Color(0xFF363B4C),
    rim = Color(0xFF3A3E4E),
    shade = Color(0xFF000000),
    line = Color(0xFF454A5C),
    edge = Color(0xFF363A49),
    textPrimary = Color(0xFFF5F7FF),
    textSecondary = Color(0xFFCDD1DE),
    textMuted = Color(0xFFA8ADBE),
    accent = Color(0xFF3B78EE),
    accentLamp = Color(0xFFFFCF7A),
    focusRing = Color(0xFF9CC0FF),
    outlineNear = Color(0xFF4FCBFF),
    outlineFar = Color(0xFFA97BFF),
    success = Color(0xFF7FE0AE),
    warning = Color(0xFFFFC46B),
    danger = Color(0xFFFF9DA6),
    scrim = Color(0xFF000000),
    pieceTop = Color(0xFF3B4053),
    pieceLow = Color(0xFF272B39),
    trayTop = Color(0xFF212532),
    trayLow = Color(0xFF151823),
    glint = Color(0xFF68708C),
)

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

/** The same glaze, deep enough all the way up to carry white words. */
fun Color.wordGlaze(dim: Boolean = false): Pair<Color, Color> {
    val solid = asSolid()
    val (top, low) = solid.glaze(dim)
    // The light only takes it as far as words allow.
    return lerp(solid, top, 0.4f).asSolid() to lerp(solid, low, 0.6f)
}
