package dev.cordless.loft.ui.components

import androidx.compose.runtime.Composable
import dev.cordless.loft.R
import dev.cordless.loft.core.settings.ThemeRecipe

/** The name on a theme's card. */
val ThemeRecipe.title: UiText
    get() = when {
        id == ThemeRecipe.SHIRO -> text(R.string.settings_theme_shiro)
        id == ThemeRecipe.KURO -> text(R.string.settings_theme_kuro)
        name.isBlank() -> text(R.string.theme_unnamed)
        else -> text(name)
    }

@Composable
fun ThemeRecipe.titleNow(): String = title.get()
