package dev.cordless.loft.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Colour roles. Screens name a role, never a value, so a theme can swap the whole set. */
@Immutable
data class LoftColors(
    val bgBase: Color,
    val bgRaised: Color,
    val surface: Color,
    val surfaceFocused: Color,
    val line: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentLamp: Color,
    val focusRing: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val scrim: Color,
)

val NightColors = LoftColors(
    bgBase = Color(0xFF111316),
    bgRaised = Color(0xFF16181C),
    surface = Color(0xFF1D2026),
    surfaceFocused = Color(0xFF272B33),
    line = Color(0xFF2B3038),
    textPrimary = Color(0xFFF4F4F2),
    textSecondary = Color(0xFFB4B8BF),
    // The design doc proposes #7C828B, which misses 4.5:1 on `surface`. Lifted until it passes.
    textMuted = Color(0xFF8D939C),
    accentLamp = Color(0xFFEFC98A),
    focusRing = Color(0xFFF4F4F2),
    success = Color(0xFF86C99C),
    warning = Color(0xFFE8B868),
    danger = Color(0xFFE48B8B),
    scrim = Color(0xFF000000),
)

/** How panels and tiles are drawn. Glass lets the backdrop through; there is no live blur. */
@Immutable
data class LoftMaterial(
    val panelAlpha: Float,
    val tileAlpha: Float,
    val tileFocusedAlpha: Float,
    val edgeTopAlpha: Float,
    val edgeBottomAlpha: Float,
)

val GlassMaterial = LoftMaterial(
    panelAlpha = 0.98f,
    tileAlpha = 0.66f,
    tileFocusedAlpha = 0.86f,
    edgeTopAlpha = 0.16f,
    edgeBottomAlpha = 0.04f,
)

/** One muted hue per system, used only as a small tab or the ambient tint. */
val SystemHues = listOf(
    Color(0xFF7E93B8), Color(0xFFB58A7A), Color(0xFF7FA693), Color(0xFFA58CB4),
    Color(0xFFB7A070), Color(0xFF74A3AD), Color(0xFFB07F93), Color(0xFF8F9A78),
)
