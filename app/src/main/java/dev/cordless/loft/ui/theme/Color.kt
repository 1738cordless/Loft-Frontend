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
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    /** A strong fill that always carries white words. */
    val accent: Color,
    val accentLamp: Color,
    val focusRing: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val scrim: Color,
) {
    /** Empty grid cells sit directly on the sky, not on an opaque surface. */
    val gridOutline get() = if (isLight) lerp(line, textSecondary, 0.24f) else line

    /** The outline borrows the colour of what it holds, deepened on white and lifted on black. */
    fun ringFor(hue: Color?): Color = when {
        hue == null -> focusRing
        isLight -> lerp(hue, Color.Black, 0.14f)
        else -> lerp(hue, Color.White, 0.3f)
    }

    /** The same roles for anything printed on a coloured tile. */
    fun onFace() = copy(
        textPrimary = Color.White, textSecondary = Color.White, textMuted = Color.White,
        line = Color.White.copy(alpha = 0.3f), surface = Color.White.copy(alpha = 0.18f),
        accentLamp = Color(0xFFFFE08A), success = Color.White, warning = Color.White, danger = Color.White,
    )
}

/** Shiro, white: pearl, white rims and soft shade. */
val ShiroColors = LoftColors(
    isLight = true,
    skyFar = Color(0xFFF5F6FA),
    skyNear = Color(0xFFE9EBF4),
    dots = Color(0xFFD9DCE9),
    bgBase = Color(0xFFF5F6FA),
    bgRaised = Color(0xFFFFFFFF),
    surface = Color(0xFFF0F1F7),
    surfaceFocused = Color(0xFFFFFFFF),
    rim = Color(0xFFFFFFFF),
    shade = Color(0xFF7F86AC),
    line = Color(0xFFD3D6E4),
    textPrimary = Color(0xFF2A2D3E),
    textSecondary = Color(0xFF4E5369),
    textMuted = Color(0xFF555A71),
    accent = Color(0xFF3B78EE),
    accentLamp = Color(0xFFBF5B08),
    focusRing = Color(0xFF2B6FE3),
    success = Color(0xFF16805A),
    warning = Color(0xFFAD5E00),
    danger = Color(0xFFCB2F42),
    scrim = Color(0xFF10183A),
)

/** Kuro, black: the same cushions with the lights out, dark enough for screens that switch black pixels off. */
val KuroColors = LoftColors(
    isLight = false,
    skyFar = Color(0xFF08090C),
    skyNear = Color(0xFF14161D),
    dots = Color(0xFF1E212B),
    bgBase = Color(0xFF07080C),
    bgRaised = Color(0xFF1B1D26),
    surface = Color(0xFF252834),
    surfaceFocused = Color(0xFF343847),
    rim = Color(0xFF3A3E4E),
    shade = Color(0xFF000000),
    line = Color(0xFF454A5C),
    textPrimary = Color(0xFFF5F7FF),
    textSecondary = Color(0xFFCDD1DE),
    textMuted = Color(0xFFA8ADBE),
    accent = Color(0xFF3B78EE),
    accentLamp = Color(0xFFFFCF7A),
    focusRing = Color(0xFF9CC0FF),
    success = Color(0xFF7FE0AE),
    warning = Color(0xFFFFC46B),
    danger = Color(0xFFFF9DA6),
    scrim = Color(0xFF000000),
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

/** The colour next door on the wheel, for the far end of the outline: blue runs to violet, orange to pink. */
fun Color.neighbour(): Color {
    val most = maxOf(red, green, blue)
    val least = minOf(red, green, blue)
    if (most - least < 0.02f) return this
    val span = most - least
    val turn = when (most) {
        red -> ((green - blue) / span + 6f) % 6f
        green -> (blue - red) / span + 2f
        else -> (red - green) / span + 4f
    } * 60f
    val warm = turn < 60f || turn > 300f
    return Color.hsv((turn + if (warm) 320f else 45f) % 360f, span / most, most)
}
