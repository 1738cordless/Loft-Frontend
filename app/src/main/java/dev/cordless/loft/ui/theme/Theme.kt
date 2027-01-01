package dev.cordless.loft.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import dev.cordless.loft.core.settings.CardKind
import dev.cordless.loft.core.settings.KuroRecipe
import dev.cordless.loft.core.settings.ShiroRecipe
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.ui.components.get

/** Everything a theme may change. Layout and controls are deliberately not in here. */
@Immutable
data class LoftThemeSpec(
    val recipe: ThemeRecipe,
    val colors: LoftColors,
    val type: LoftType = PuffyType,
) {
    val id get() = recipe.id

    /** How strongly the focused thing colours the light at the hinge. */
    val artTint get() = if (colors.isLight) 0.13f else 0.2f
}

val ShiroTheme = LoftThemeSpec(ShiroRecipe, ShiroColors)
val KuroTheme = LoftThemeSpec(KuroRecipe, KuroColors)

fun themeOf(recipe: ThemeRecipe): LoftThemeSpec = when (recipe) {
    ShiroRecipe -> ShiroTheme
    KuroRecipe -> KuroTheme
    else -> LoftThemeSpec(recipe, paletteOf(recipe))
}

private val LocalTheme = staticCompositionLocalOf { ShiroTheme }
private val LocalReduceMotion = staticCompositionLocalOf { false }

object Loft {
    val colors: LoftColors @Composable @ReadOnlyComposable get() = LocalTheme.current.colors
    val type: LoftType @Composable @ReadOnlyComposable get() = LocalTheme.current.type
    val recipe: ThemeRecipe @Composable @ReadOnlyComposable get() = LocalTheme.current.recipe
    val artTint: Float @Composable @ReadOnlyComposable get() = LocalTheme.current.artTint
    val reduceMotion: Boolean @Composable @ReadOnlyComposable get() = LocalReduceMotion.current
}

@Composable
fun LoftTheme(reduceMotion: Boolean, recipe: ThemeRecipe = ShiroRecipe, content: @Composable () -> Unit) {
    val theme = remember(recipe) { themeOf(recipe) }
    CompositionLocalProvider(LocalTheme provides theme, LocalReduceMotion provides reduceMotion, content = content)
}

/** Another theme than the one in use, for a picture of it. Only colours: corners and lines are measured by whoever draws. */
@Composable
fun InTheme(recipe: ThemeRecipe, content: @Composable () -> Unit) {
    val theme = remember(recipe) { themeOf(recipe) }
    CompositionLocalProvider(LocalTheme provides theme, content = content)
}

/** The same theme with the lights on or off, for a picture that can only be seen against one of the two. Null changes nothing. */
@Composable
fun InLight(light: Boolean?, content: @Composable () -> Unit) {
    val theme = LocalTheme.current
    val tuned = remember(theme, light) { 
        // The cards on the other screen stay as they are, and the console on this one goes with them.
        if (light == null || light == theme.colors.isLight) theme
        else themeOf(theme.recipe.copy(dark = !light, cards = if (theme.recipe.hasPaleCards) CardKind.White else CardKind.Black))
    }
    CompositionLocalProvider(LocalTheme provides tuned, content = content)
}

/** Which light a marquee needs when nothing but the ground is behind it: a white one the dark, a black one the day. */
fun lightFor(brightness: Float?): Boolean? = when {
    brightness == null -> null
    brightness > 0.62f -> false
    brightness < 0.3f -> true
    else -> null
}

/** Everything inside is printed on a coloured tile, so its words and marks turn white, or into [ink]. */
@Composable
fun OnFace(ink: Color = Color.White, content: @Composable () -> Unit) {
    val theme = LocalTheme.current
    val printed = remember(theme, ink) { theme.copy(colors = theme.colors.onFace(ink)) }
    CompositionLocalProvider(LocalTheme provides printed, content = content)
}

/** Everything inside stands on what is chosen or switched on in [hue]. */
@Composable
fun OnSolid(hue: Color, content: @Composable () -> Unit) = OnFace(Loft.colors.solidInk(hue), content)

/** Puts [paper], the colours outside a coloured tile, back for something that lies on it and has a ground of its own. */
@Composable
fun OnPaper(paper: LoftColors, content: @Composable () -> Unit) {
    val theme = LocalTheme.current
    val plain = remember(theme, paper) { theme.copy(colors = paper) }
    CompositionLocalProvider(LocalTheme provides plain, content = content)
}
