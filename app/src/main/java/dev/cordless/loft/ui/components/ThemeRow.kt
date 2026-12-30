package dev.cordless.loft.ui.components

import dev.cordless.loft.R
import dev.cordless.loft.core.settings.ThemeChoice
import dev.cordless.loft.ui.theme.AllThemes

/** Shiro or Kuro, the same drop-down wherever it is offered. */
fun themeRow(chosen: ThemeChoice, onChoose: (ThemeChoice) -> Unit) = RowItem.Choice(
    "theme", text(R.string.settings_theme), text(R.string.settings_theme_about), R.drawable.ic_palette,
    options = AllThemes.map { text(it.id.label) },
    marks = AllThemes.map { OptionMark.Paper(it.colors) },
    selected = AllThemes.indexOfFirst { it.id == chosen },
) { index -> onChoose(AllThemes[index].id) }

val ThemeChoice.label get() = if (this == ThemeChoice.Shiro) R.string.settings_theme_shiro else R.string.settings_theme_kuro
