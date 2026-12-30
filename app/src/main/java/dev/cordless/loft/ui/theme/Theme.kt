package dev.cordless.loft.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

/** Everything a theme may change. Layout and controls are deliberately not in here. */
@Immutable
data class LoftThemeSpec(
    val id: String,
    val colors: LoftColors,
    val type: LoftType,
    val material: LoftMaterial,
    val artTint: Float,
)

val NightTheme = LoftThemeSpec("night", NightColors, NightType, GlassMaterial, artTint = 0.16f)

private val LocalTheme = staticCompositionLocalOf { NightTheme }
private val LocalReduceMotion = staticCompositionLocalOf { false }

object Loft {
    val colors: LoftColors @Composable @ReadOnlyComposable get() = LocalTheme.current.colors
    val type: LoftType @Composable @ReadOnlyComposable get() = LocalTheme.current.type
    val material: LoftMaterial @Composable @ReadOnlyComposable get() = LocalTheme.current.material
    val artTint: Float @Composable @ReadOnlyComposable get() = LocalTheme.current.artTint
    val reduceMotion: Boolean @Composable @ReadOnlyComposable get() = LocalReduceMotion.current
}

@Composable
fun LoftTheme(reduceMotion: Boolean, spec: LoftThemeSpec = NightTheme, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTheme provides spec, LocalReduceMotion provides reduceMotion, content = content)
}
