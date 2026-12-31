package dev.cordless.loft.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import dev.cordless.loft.core.settings.ThemeChoice

/** Everything a theme may change. Layout and controls are deliberately not in here. */
@Immutable
data class LoftThemeSpec(
    val id: ThemeChoice,
    val colors: LoftColors,
    val type: LoftType,
    /** How strongly the focused thing colours the sky. */
    val artTint: Float,
)

val ShiroTheme = LoftThemeSpec(ThemeChoice.Shiro, ShiroColors, PuffyType, artTint = 0.15f)
val KuroTheme = LoftThemeSpec(ThemeChoice.Kuro, KuroColors, PuffyType, artTint = 0.2f)

val AllThemes = listOf(ShiroTheme, KuroTheme)

fun themeFor(choice: ThemeChoice) = AllThemes.first { it.id == choice }

private val LocalTheme = staticCompositionLocalOf { ShiroTheme }
private val LocalReduceMotion = staticCompositionLocalOf { false }

object Loft {
    val colors: LoftColors @Composable @ReadOnlyComposable get() = LocalTheme.current.colors
    val type: LoftType @Composable @ReadOnlyComposable get() = LocalTheme.current.type
    val artTint: Float @Composable @ReadOnlyComposable get() = LocalTheme.current.artTint
    val reduceMotion: Boolean @Composable @ReadOnlyComposable get() = LocalReduceMotion.current
}

@Composable
fun LoftTheme(reduceMotion: Boolean, choice: ThemeChoice = ThemeChoice.Shiro, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTheme provides themeFor(choice), LocalReduceMotion provides reduceMotion, content = content)
}

/** Everything inside is printed on a coloured tile, so its words and marks turn white. */
@Composable
fun OnFace(content: @Composable () -> Unit) {
    val theme = LocalTheme.current
    val printed = remember(theme) { theme.copy(colors = theme.colors.onFace()) }
    val plain = LocalPlainTheme.current ?: theme
    CompositionLocalProvider(LocalTheme provides printed, LocalPlainTheme provides plain, content = content)
}

/** The theme's own colours again, for a piece of porcelain that lies on something coloured. */
@Composable
fun OffFace(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalTheme provides (LocalPlainTheme.current ?: LocalTheme.current), LocalPlainTheme provides null, content = content)

private val LocalPlainTheme = staticCompositionLocalOf<LoftThemeSpec?> { null }
